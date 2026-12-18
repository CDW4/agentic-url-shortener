package com.example.shortener.web;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.shortener.support.ApiTestSupport;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;

class LinkApiIntegrationTest extends ApiTestSupport {

    @Test
    void createsLinkAndRedirects() throws Exception {
        var link = createLink("https://example.com/landing?x=1");
        String code = link.get("code").asText();

        org.assertj.core.api.Assertions.assertThat(code).hasSize(7);
        org.assertj.core.api.Assertions.assertThat(link.get("shortUrl").asText()).isEqualTo("http://sho.rt/" + code);

        mvc.perform(get("/" + code))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "https://example.com/landing?x=1"))
                .andExpect(header().string("Cache-Control", "private, max-age=0"));
    }

    @Test
    void createReturnsLocationHeader() throws Exception {
        mvc.perform(post("/api/v1/links").header("X-API-Key", API_KEY)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"url\":\"https://example.com\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("/api/v1/links/")));
    }

    @Test
    void customAliasAndConflict() throws Exception {
        createLink(Map.of("url", "https://example.com", "customAlias", "launch"));
        mvc.perform(post("/api/v1/links").header("X-API-Key", API_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://other.example\",\"customAlias\":\"launch\"}"))
                .andExpect(status().isConflict())
                .andExpect(header().string("Content-Type", startsWith("application/problem+json")))
                .andExpect(jsonPath("$.title").value("Alias unavailable"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"api", "actuator"})
    void reservedAliasesRejected(String alias) throws Exception {
        mvc.perform(post("/api/v1/links").header("X-API-Key", API_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://e.example\",\"customAlias\":\"" + alias + "\"}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @ParameterizedTest
    @ValueSource(strings = {"javascript:alert(1)", "ftp://x.example", "https://u:p@x.example", "http://sho.rt/x"})
    void unsafeUrlsRejected(String url) throws Exception {
        mvc.perform(post("/api/v1/links").header("X-API-Key", API_KEY)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"url\":\"" + url + "\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.title").value("Invalid URL"));
    }

    @Test
    void validationAndUnknownFieldsRejected() throws Exception {
        mvc.perform(post("/api/v1/links").header("X-API-Key", API_KEY)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"url\":\"\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.title").value("Validation failed"));
        mvc.perform(post("/api/v1/links").header("X-API-Key", API_KEY)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"url\":\"https://e.example\",\"admin\":true}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void writesRequireApiKey() throws Exception {
        mvc.perform(post("/api/v1/links").contentType(MediaType.APPLICATION_JSON).content("{\"url\":\"https://e.example\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "ApiKey"));
        mvc.perform(post("/api/v1/links").header("X-API-Key", "nope")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"url\":\"https://e.example\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void statsCountClicksPerDayAndReferrer() throws Exception {
        String code = createLink("https://example.com/stats").get("code").asText();
        mvc.perform(get("/" + code).header("Referer", "https://news.example/a"));
        mvc.perform(get("/" + code).header("Referer", "https://news.example/a"));
        clock.advance(Duration.ofDays(1));
        mvc.perform(get("/" + code));

        mvc.perform(get("/api/v1/links/" + code + "/stats").header("X-API-Key", API_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalClicks").value(3))
                .andExpect(jsonPath("$.daily", hasSize(2)))
                .andExpect(jsonPath("$.daily[0].clicks").value(2))
                .andExpect(jsonPath("$.topReferrers[0].referrer").value("https://news.example/a"))
                .andExpect(jsonPath("$.topReferrers[0].clicks").value(2));
    }

    @Test
    void statsRequireApiKey() throws Exception {
        String code = createLink("https://example.com").get("code").asText();
        mvc.perform(get("/api/v1/links/" + code + "/stats")).andExpect(status().isUnauthorized());
    }

    @Test
    void publicMetadataLookup() throws Exception {
        String code = createLink("https://example.com/meta").get("code").asText();
        mvc.perform(get("/api/v1/links/" + code))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetUrl").value("https://example.com/meta"));
    }

    @Test
    void deleteThenGone() throws Exception {
        String code = createLink("https://example.com/del").get("code").asText();
        mvc.perform(get("/" + code)).andExpect(status().isFound()); // warms the cache
        mvc.perform(delete("/api/v1/links/" + code).header("X-API-Key", API_KEY)).andExpect(status().isNoContent());
        mvc.perform(get("/" + code)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/links/" + code).header("X-API-Key", API_KEY)).andExpect(status().isNotFound());
    }

    @Test
    void unknownCodeIsProblemJson() throws Exception {
        mvc.perform(get("/nope123"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Link not found"));
    }

    @Test
    void requestIdEchoedOrGenerated() throws Exception {
        mvc.perform(get("/actuator/health").header("X-Request-ID", "abc-123"))
                .andExpect(header().string("X-Request-ID", "abc-123"));
        mvc.perform(get("/actuator/health").header("X-Request-ID", "bad id!"))
                .andExpect(header().string("X-Request-ID", matchesPattern("[0-9a-f]{32}")));
    }

    @Test
    void healthProbes() throws Exception {
        mvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());
        mvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk());
    }
}
