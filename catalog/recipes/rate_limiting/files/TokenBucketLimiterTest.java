package com.example.shortener.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class TokenBucketLimiterTest {

    private final AtomicLong now = new AtomicLong();

    @Test
    void burstThenThrottleThenRefill() {
        TokenBucketLimiter limiter = new TokenBucketLimiter(60, 3, 100, now::get); // 1 token/s
        for (int i = 0; i < 3; i++) {
            assertThat(limiter.tryAcquire("a").allowed()).isTrue();
        }
        TokenBucketLimiter.Decision denied = limiter.tryAcquire("a");
        assertThat(denied.allowed()).isFalse();
        assertThat(denied.retryAfterSeconds()).isEqualTo(1);
        now.addAndGet(1_000_000_000L);
        assertThat(limiter.tryAcquire("a").allowed()).isTrue();
    }

    @Test
    void clientsAreIndependent() {
        TokenBucketLimiter limiter = new TokenBucketLimiter(60, 1, 100, now::get);
        assertThat(limiter.tryAcquire("a").allowed()).isTrue();
        assertThat(limiter.tryAcquire("a").allowed()).isFalse();
        assertThat(limiter.tryAcquire("b").allowed()).isTrue();
    }

    @Test
    void memoryIsBounded() {
        TokenBucketLimiter limiter = new TokenBucketLimiter(60, 1, 2, now::get);
        limiter.tryAcquire("a");
        limiter.tryAcquire("b");
        limiter.tryAcquire("c");
        assertThat(limiter.trackedClients()).isEqualTo(2);
    }

    @Test
    void rejectsInvalidConfiguration() {
        assertThatThrownBy(() -> new TokenBucketLimiter(0, 1, 1, now::get)).isInstanceOf(IllegalArgumentException.class);
    }
}
