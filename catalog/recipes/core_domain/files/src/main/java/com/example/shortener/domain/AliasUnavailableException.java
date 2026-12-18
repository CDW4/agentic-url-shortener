package com.example.shortener.domain;

/** The custom alias is already taken. */
public class AliasUnavailableException extends ShortenerException {

    public AliasUnavailableException(String message) {
        super(message);
    }
}
