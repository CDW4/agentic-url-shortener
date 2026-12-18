package com.example.shortener.domain;

import java.security.SecureRandom;
import org.springframework.stereotype.Component;

/**
 * Random base62 codes from a CSPRNG. Unpredictable codes mean nobody can enumerate other
 * people's links (unlike sequential IDs). 62^7 is about 3.5e12 codes; the caller retries
 * a bounded number of times on collision.
 */
@Component
public class RandomCodeGenerator implements CodeGenerator {

    static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";

    private final SecureRandom random = new SecureRandom();

    @Override
    public String next(int length) {
        if (length < 1) {
            throw new IllegalArgumentException("length must be positive");
        }
        StringBuilder code = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }
}
