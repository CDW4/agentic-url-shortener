package com.example.shortener.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ApiKeyFilterTest {

    @ParameterizedTest
    @CsvSource({
        "POST, /api/v1/links, true",
        "GET, /api/v1/links/abc, false",
        "GET, /api/v1/links/abc/stats, true",
        "DELETE, /api/v1/links/abc, true",
        "GET, /abc1234, false",
        "GET, /actuator/health, false"
    })
    void protectsTheRightRoutes(String method, String path, boolean expected) {
        assertThat(ApiKeyFilter.requiresKey(method, path)).isEqualTo(expected);
    }
}
