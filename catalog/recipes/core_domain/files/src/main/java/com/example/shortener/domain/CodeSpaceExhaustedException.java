package com.example.shortener.domain;

/** No free short code was found within the bounded number of attempts. */
public class CodeSpaceExhaustedException extends ShortenerException {

    public CodeSpaceExhaustedException(String message) {
        super(message);
    }
}
