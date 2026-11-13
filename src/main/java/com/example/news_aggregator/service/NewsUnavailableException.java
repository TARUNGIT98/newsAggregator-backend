package com.example.news_aggregator.service;

/** The news provider failed or refused the request; surfaced to clients as 502. */
public class NewsUnavailableException extends RuntimeException {

    public NewsUnavailableException(String message) {
        super(message);
    }

    public NewsUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
