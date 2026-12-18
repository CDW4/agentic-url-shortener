package com.example.shortener.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.shortener.support.ApiTestSupport;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;

class LinkExpirationIntegrationTest extends ApiTestSupport {

    @Test
    void linkWithoutExpiryKeepsWorking() throws Exception {
        var link = createLink("https://example.com/forever");
        assertThat(link.get("expiresAt").isNull()).isTrue();
        clock.advance(Duration.ofDays(3650));
        mvc.perform(get("/" + link.get("code").asText())).andExpect(status().isFound());
    }

    @Test
    void expiredLinkReturns410() throws Exception {
        Instant created = clock.instant();
        var link = createLink(Map.of("url", "https://example.com/promo", "expiresInSeconds", 3600));
        assertThat(Instant.parse(link.get("expiresAt").asText())).isEqualTo(created.plusSeconds(3600));
        String code = link.get("code").asText();
        mvc.perform(get("/" + code)).andExpect(status().isFound());

        clock.advance(Duration.ofSeconds(3600));
        mvc.perform(get("/" + code))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.title").value("Link expired"));
    }

    @Test
    void expiryIsEnforcedEvenWhenCached() throws Exception {
        String code = createLink(Map.of("url", "https://example.com/c", "expiresInSeconds", 120)).get("code").asText();
        mvc.perform(get("/" + code)).andExpect(status().isFound()); // warms the cache
        clock.advance(Duration.ofSeconds(121));
        mvc.perform(get("/" + code)).andExpect(status().isGone());
    }

    @Test
    void statsAndMetadataStayAvailableAfterExpiry() throws Exception {
        String code = createLink(Map.of("url", "https://example.com/s", "expiresInSeconds", 60)).get("code").asText();
        mvc.perform(get("/" + code));
        clock.advance(Duration.ofSeconds(61));
        mvc.perform(get("/api/v1/links/" + code)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/links/" + code + "/stats").header("X-API-Key", API_KEY))
                .andExpect(jsonPath("$.totalClicks").value(1));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 59, 31_536_001})
    void expiryBoundsAreValidated(int seconds) throws Exception {
        mvc.perform(post("/api/v1/links").header("X-API-Key", API_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://e.example\",\"expiresInSeconds\":" + seconds + "}"))
                .andExpect(status().isUnprocessableEntity());
    }
}
