package com.example.shortener.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.example.shortener.support.ApiTestSupport;
import com.fasterxml.jackson.databind.JsonNode;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * Exports the OpenAPI contract to build/openapi.json (the orchestrator's contract check reads
 * it) and asserts the core operations and their security are present.
 */
class OpenApiContractTest extends ApiTestSupport {

    @Test
    void exportsContract() throws Exception {
        String body = mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
        JsonNode spec = json.readTree(body);
        Path out = Path.of("build", "openapi.json");
        Files.createDirectories(out.getParent());
        Files.writeString(out, json.writerWithDefaultPrettyPrinter().writeValueAsString(spec));

        JsonNode paths = spec.get("paths");
        assertThat(paths.has("/api/v1/links")).isTrue();
        assertThat(paths.has("/api/v1/links/{code}")).isTrue();
        assertThat(paths.has("/api/v1/links/{code}/stats")).isTrue();
        assertThat(paths.has("/{code}")).isTrue();
        assertThat(paths.at("/~1api~1v1~1links/post/security").isMissingNode()).isFalse();
        assertThat(paths.at("/~1api~1v1~1links~1{code}/get/security").isMissingNode()).isTrue();
    }
}
