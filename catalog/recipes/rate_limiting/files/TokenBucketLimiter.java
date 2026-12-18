package com.example.shortener.ratelimit;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * Per-client token bucket. Thread-safe; memory is bounded by evicting the least recently
 * seen clients. Limits are per instance: behind a load balancer a shared store (e.g. Redis)
 * is the scale-out path.
 */
public final class TokenBucketLimiter {

    public record Decision(boolean allowed, long retryAfterSeconds) {}

    private record Bucket(double tokens, long lastNanos) {}

    private final double tokensPerNano;
    private final double burst;
    private final LongSupplier nanoTime;
    private final Map<String, Bucket> buckets;

    public TokenBucketLimiter(int requestsPerMinute, int burst, int maxClients, LongSupplier nanoTime) {
        if (requestsPerMinute < 1 || burst < 1 || maxClients < 1) {
            throw new IllegalArgumentException("rate, burst and maxClients must be >= 1");
        }
        this.tokensPerNano = requestsPerMinute / 60e9;
        this.burst = burst;
        this.nanoTime = nanoTime;
        this.buckets = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Bucket> eldest) {
                return size() > maxClients;
            }
        };
    }

    public synchronized Decision tryAcquire(String clientKey) {
        long now = nanoTime.getAsLong();
        Bucket bucket = buckets.getOrDefault(clientKey, new Bucket(burst, now));
        double tokens = Math.min(burst, bucket.tokens() + (now - bucket.lastNanos()) * tokensPerNano);
        if (tokens >= 1.0) {
            buckets.put(clientKey, new Bucket(tokens - 1.0, now));
            return new Decision(true, 0);
        }
        buckets.put(clientKey, new Bucket(tokens, now));
        long retryAfter = (long) Math.ceil((1.0 - tokens) / tokensPerNano / 1e9);
        return new Decision(false, Math.max(1, retryAfter));
    }

    synchronized int trackedClients() {
        return buckets.size();
    }
}
