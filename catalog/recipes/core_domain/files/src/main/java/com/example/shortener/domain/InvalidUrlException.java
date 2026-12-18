package com.example.shortener.domain;

/** The target URL is not acceptable. */
public class InvalidUrlException extends ShortenerException {

    public InvalidUrlException(String message) {
        super(message);
    }
}
