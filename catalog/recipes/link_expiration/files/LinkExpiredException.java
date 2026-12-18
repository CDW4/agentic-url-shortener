package com.example.shortener.domain;

/** The link existed but its expiry time has passed. */
public class LinkExpiredException extends ShortenerException {

    public LinkExpiredException(String message) {
        super(message);
    }
}
