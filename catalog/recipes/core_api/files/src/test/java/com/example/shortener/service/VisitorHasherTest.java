package com.example.shortener.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.shortener.config.ShortenerProperties;
import java.util.List;
import org.junit.jupiter.api.Test;

class VisitorHasherTest {

    private static VisitorHasher hasher(String salt) {
        return new VisitorHasher(new ShortenerProperties("http://sho.rt", List.of(), 7, 2048, 60, 100, salt, 3));
    }

    @Test
    void hashIsStableSaltedAndNeverTheRawIp() {
        String hash = hasher("a").hash("203.0.113.9");
        assertThat(hash).hasSize(32).doesNotContain("203.0.113.9").isEqualTo(hasher("a").hash("203.0.113.9"));
        assertThat(hasher("b").hash("203.0.113.9")).isNotEqualTo(hash);
    }

    @Test
    void blankIpHasNoHash() {
        assertThat(hasher("a").hash(null)).isNull();
        assertThat(hasher("a").hash(" ")).isNull();
    }
}
