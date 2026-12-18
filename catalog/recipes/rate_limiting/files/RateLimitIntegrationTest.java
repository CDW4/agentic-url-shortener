package com.example.shortener.ratelimit;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "shortener.rate-limit.requests-per-minute=60",
    "shortener.rate-limit.burst=2",
    "spring.datasource.url=jdbc:h2:mem:ratelimit;DB_CLOSE_DELAY=-1;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE"
})
class RateLimitIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void overLimitGets429WithRetryAfterAndRequestId() throws Exception {
        mvc.perform(get("/api/v1/links/missing1")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/links/missing1")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/links/missing1"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "1"))
                .andExpect(header().string("Content-Type", startsWith("application/problem+json")))
                .andExpect(header().exists("X-Request-ID"));
    }

    @Test
    void healthProbesAreNeverLimited() throws Exception {
        for (int i = 0; i < 5; i++) {
            mvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());
        }
    }
}
