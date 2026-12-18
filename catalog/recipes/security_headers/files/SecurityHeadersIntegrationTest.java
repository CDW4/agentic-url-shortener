package com.example.shortener.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.shortener.support.ApiTestSupport;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.ResultActions;

class SecurityHeadersIntegrationTest extends ApiTestSupport {

    private static void assertHeaders(ResultActions result) throws Exception {
        for (var entry : SecurityHeadersFilter.HEADERS.entrySet()) {
            result.andExpect(header().string(entry.getKey(), entry.getValue()));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/health", "/api/v1/links/missing1", "/missing1"})
    void headersOnEveryResponse(String path) throws Exception {
        assertHeaders(mvc.perform(get(path)));
    }

    @org.junit.jupiter.api.Test
    void headersOnRedirects() throws Exception {
        String code = createLink("https://example.com/h").get("code").asText();
        assertHeaders(mvc.perform(get("/" + code)).andExpect(status().isFound()));
    }
}
