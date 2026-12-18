package com.example.shortener.service;

import com.example.shortener.config.ShortenerProperties;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Salted HMAC of the client IP. Lets analytics count distinct visitors without ever
 * storing a raw IP address (personal data).
 */
@Component
public class VisitorHasher {

    private final SecretKeySpec key;

    public VisitorHasher(ShortenerProperties properties) {
        this.key = new SecretKeySpec(properties.visitorHashSalt().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    public String hash(String clientIp) {
        if (clientIp == null || clientIp.isBlank()) {
            return null;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            byte[] digest = mac.doFinal(clientIp.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest).substring(0, 32);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 unavailable", e);
        }
    }
}
