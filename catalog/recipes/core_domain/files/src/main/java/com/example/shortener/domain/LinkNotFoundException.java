package com.example.shortener.domain;

/** No live link has this code. */
public class LinkNotFoundException extends ShortenerException {

    public LinkNotFoundException(String message) {
        super(message);
    }
}
