package com.demo.ranktracker;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.restclient.test.autoconfigure.RestClientTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@RestClientTest(SearchApiClient.class)
@TestPropertySource(properties = {
        "search.api-key=test-api-key",
        "search.base-url=https://www.searchapi.io/api/v1/search"
})
class SearchApiClientTest {

    @Autowired
    private SearchApiClient client;

    @Autowired
    private MockRestServiceServer server;

    @Test
    void fetchesAndParsesOrganicResults() {
        String json = """
                {
                  "organic_results": [
                    {"position": 1, "link": "https://spring.io/guides", "domain": "spring.io"},
                    {"position": 6, "link": "https://www.baeldung.com/java-8-streams", "domain": "www.baeldung.com"}
                  ]
                }
                """;

        server.expect(requestTo(containsString("engine=google_rank_tracking")))
                .andExpect(requestTo(containsString("gl=in")))
                .andExpect(requestTo(containsString("device=mobile")))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "test-api-key"))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        List<SearchApiClient.Result> results = client.top100("java streams", "in", "mobile");

        assertThat(results).hasSize(2);
        assertThat(results.get(0).domain()).isEqualTo("spring.io");
        assertThat(results.get(1).position()).isEqualTo(6);
        server.verify();
    }

    @Test
    void translatesUnauthorizedAndRateLimitErrors() {
        server.expect(requestTo(containsString("q=spring")))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> client.top100("spring"))
                .isInstanceOf(SearchApiException.class)
                .hasMessageContaining("Invalid or unauthorized SearchApi key");

        server.reset();
        server.expect(requestTo(containsString("q=spring")))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThatThrownBy(() -> client.top100("spring"))
                .isInstanceOf(SearchApiException.class)
                .hasMessageContaining("rate limit or monthly credit quota");
    }

    @Test
    void rejectsMissingOrDemoKeyBeforeMakingHttpCall() {
        SearchApiClient demoClient = new SearchApiClient(RestClient.builder(), "demo", "https://example.com");
        assertThatThrownBy(() -> demoClient.top100("java"))
                .isInstanceOf(SearchApiException.class)
                .hasMessageContaining("missing or set to 'demo'");
    }
}
