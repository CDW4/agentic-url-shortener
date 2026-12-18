package com.example.shortener.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** Shared setup for HTTP-level tests: in-memory database, test API key, movable clock. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
@TestPropertySource(properties = {
    "shortener.api-keys=test-key",
    "shortener.base-url=http://sho.rt",
    "shortener.visitor-hash-salt=test-salt",
    "spring.datasource.url=jdbc:h2:mem:api;DB_CLOSE_DELAY=-1;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE"
})
public abstract class ApiTestSupport {

    public static final String API_KEY = "test-key";

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected ObjectMapper json;

    @Autowired
    protected MutableClock clock;

    protected JsonNode createLink(Map<String, Object> body) throws Exception {
        String response = mvc.perform(post("/api/v1/links")
                        .header("X-API-Key", API_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(response);
    }

    protected JsonNode createLink(String url) throws Exception {
        return createLink(Map.of("url", url));
    }
}
