package com.example.shortener.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class UrlNormalizerTest {

    private static String norm(String url) {
        return UrlNormalizer.normalize(url, 2048, Set.of("sho.rt"));
    }

    @Test
    void lowercasesSchemeAndHostKeepsPathQueryFragment() {
        assertThat(norm("  HTTPS://Example.COM/Path?q=1#frag ")).isEqualTo("https://example.com/Path?q=1#frag");
    }

    @Test
    void keepsPortAndIpv6() {
        assertThat(norm("http://example.com:8080/x")).isEqualTo("http://example.com:8080/x");
        assertThat(norm("http://[::1]:8080/")).isEqualTo("http://[::1]:8080/");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "javascript:alert(1)",
        "data:text/html,<script>alert(1)</script>",
        "file:///etc/passwd",
        "ftp://example.com/file",
        "example.com/no-scheme",
        "https://",
        "https://user:pass@example.com/",
        "https://example.com/has space",
        "https://example.com/\u0000",
        "https://example.com:99999/",
        "http://exa mple.com/",
        "https://SHO.RT/loop",
        ""
    })
    void rejectsUnsafeOrMalformed(String url) {
        assertThatThrownBy(() -> norm(url)).isInstanceOf(InvalidUrlException.class);
    }

    @Test
    void rejectsNullAndTooLong() {
        assertThatThrownBy(() -> norm(null)).isInstanceOf(InvalidUrlException.class);
        assertThatThrownBy(() -> UrlNormalizer.normalize("https://example.com/" + "a".repeat(100), 50, Set.of()))
                .hasMessageContaining("at most");
    }
}
