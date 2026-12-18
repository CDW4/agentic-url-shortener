package com.example.shortener.domain;

/** The custom alias is not acceptable. */
public class InvalidAliasException extends ShortenerException {

    public InvalidAliasException(String message) {
        super(message);
    }
}
