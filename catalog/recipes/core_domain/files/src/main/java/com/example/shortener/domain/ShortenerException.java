package com.example.shortener.domain;

/**
 * Base class for expected, client-facing domain errors. The HTTP status for each
 * subclass is decided in the web layer, not here.
 */
public abstract class ShortenerException extends RuntimeException {

    protected ShortenerException(String message) {
        super(message);
    }
}
