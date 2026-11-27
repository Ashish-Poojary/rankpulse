package com.demo.ranktracker;

/**
 * Thrown when querying SearchApi fails due to configuration, rate limits, or network errors.
 */
public class SearchApiException extends RuntimeException {

    public SearchApiException(String message) {
        super(message);
    }

    public SearchApiException(String message, Throwable cause) {
        super(message, cause);
    }
}
