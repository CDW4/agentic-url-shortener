package com.example.shortener.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** With no API keys configured the write API must be closed, not open. */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:nokeys;DB_CLOSE_DELAY=-1;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE"
})
class ApiKeyDisabledIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void writeApiFailsClosed() throws Exception {
        mvc.perform(post("/api/v1/links").header("X-API-Key", "anything")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"url\":\"https://e.example\"}"))
                .andExpect(status().isServiceUnavailable());
    }
}
