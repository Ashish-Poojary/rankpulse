package com.demo.ranktracker;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;

/**
 * Client for SearchApi's Google Rank Tracking endpoint.
 */
@Component
public class SearchApiClient {

    private final RestClient restClient;
    private final String apiKey;

    public SearchApiClient(
            RestClient.Builder builder,
            @Value("${search.api-key:}") String apiKey,
            @Value("${search.base-url:https://www.searchapi.io/api/v1/search}") String baseUrl) {
        this.apiKey = apiKey == null ? "" : apiKey.strip();
        RestClient.Builder configured = builder.baseUrl(baseUrl);
        if (!this.apiKey.isEmpty()) {
            configured.defaultHeader("Authorization", this.apiKey);
        }
        this.restClient = configured.build();
    }

    public List<Result> top100(String keyword) {
        return top100(keyword, "", "");
    }

    public List<Result> top100(String keyword, String country, String device) {
        if (apiKey.isEmpty() || "demo".equalsIgnoreCase(apiKey)) {
            throw new SearchApiException(
                    "SearchApi key is missing or set to 'demo'. Set SEARCH_API_KEY to a valid key to run live checks.");
        }

        try {
            Response response = restClient.get()
                    .uri(uriBuilder -> {
                        uriBuilder.queryParam("engine", "google_rank_tracking")
                                .queryParam("q", keyword);
                        if (country != null && !country.isBlank()) {
                            uriBuilder.queryParam("gl", country.strip().toLowerCase());
                        }
                        if (device != null && !device.isBlank()) {
                            uriBuilder.queryParam("device", device.strip().toLowerCase());
                        }
                        return uriBuilder.build();
                    })
                    .retrieve()
                    .body(Response.class);

            if (response == null || response.organicResults() == null) {
                return List.of();
            }
            return response.organicResults();
        } catch (RestClientResponseException ex) {
            throw translateHttpError(ex);
        } catch (ResourceAccessException ex) {
            throw new SearchApiException("SearchApi timed out or could not be reached. Please try again.", ex);
        } catch (RestClientException ex) {
            throw new SearchApiException("SearchApi request failed: " + ex.getMessage(), ex);
        }
    }

    private static SearchApiException translateHttpError(RestClientResponseException ex) {
        HttpStatusCode status = ex.getStatusCode();
        if (status.value() == 401 || status.value() == 403) {
            return new SearchApiException("Invalid or unauthorized SearchApi key (HTTP " + status.value() + ").", ex);
        }
        if (status.value() == 429) {
            return new SearchApiException("SearchApi rate limit or monthly credit quota reached (HTTP 429).", ex);
        }
        return new SearchApiException("SearchApi returned HTTP " + status.value() + ".", ex);
    }

    record Response(@JsonProperty("organic_results") List<Result> organicResults) {
    }

    record Result(int position, String link, String domain) {
    }
}
