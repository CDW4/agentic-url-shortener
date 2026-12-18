package com.example.shortener.web;

import com.example.shortener.config.ShortenerProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Objects;
import java.util.regex.Pattern;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * API-key authentication for every /api/v1/links request except public link lookup.
 * Fails closed: with no keys configured the protected API answers 503.
 */
@Component
@Order(1)
public class ApiKeyFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-API-Key";
    private static final Pattern PUBLIC_LOOKUP = Pattern.compile("^/api/v1/links/[^/]+$");

    private final ShortenerProperties properties;
    private final ObjectMapper objectMapper;

    public ApiKeyFilter(ShortenerProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    static boolean requiresKey(String method, String path) {
        if (!path.startsWith("/api/v1/links")) {
            return false;
        }
        return !("GET".equals(method) && PUBLIC_LOOKUP.matcher(path).matches());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!requiresKey(request.getMethod(), request.getRequestURI())) {
            chain.doFilter(request, response);
            return;
        }
        if (properties.apiKeys().isEmpty()) {
            reject(response, HttpStatus.SERVICE_UNAVAILABLE, "No API keys are configured.");
            return;
        }
        byte[] supplied = Objects.requireNonNullElse(request.getHeader(HEADER), "").getBytes(StandardCharsets.UTF_8);
        boolean matched = false;
        for (String key : properties.apiKeys()) {
            // Constant-time comparison against every key: timing leaks nothing.
            matched |= MessageDigest.isEqual(supplied, key.getBytes(StandardCharsets.UTF_8));
        }
        if (!matched) {
            response.setHeader("WWW-Authenticate", "ApiKey");
            reject(response, HttpStatus.UNAUTHORIZED, "Missing or invalid API key.");
            return;
        }
        chain.doFilter(request, response);
    }

    private void reject(HttpServletResponse response, HttpStatus status, String detail) throws IOException {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(status.getReasonPhrase());
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), problem);
    }
}
