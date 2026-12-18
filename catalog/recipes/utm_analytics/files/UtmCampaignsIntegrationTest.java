package com.example.shortener.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.shortener.support.ApiTestSupport;
import org.junit.jupiter.api.Test;

class UtmCampaignsIntegrationTest extends ApiTestSupport {

    @Test
    void campaignBreakdown() throws Exception {
        String code = createLink("https://example.com/campaign").get("code").asText();
        String[] visits = {
            "?utm_source=newsletter&utm_medium=email&utm_campaign=spring",
            "?utm_source=newsletter&utm_medium=email&utm_campaign=spring",
            "?utm_source=twitter&utm_campaign=spring",
            ""
        };
        for (String query : visits) {
            mvc.perform(get("/" + code + query)).andExpect(status().isFound());
        }
        mvc.perform(get("/api/v1/links/" + code + "/campaigns").header("X-API-Key", API_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.campaigns[0].source").value("newsletter"))
                .andExpect(jsonPath("$.campaigns[0].medium").value("email"))
                .andExpect(jsonPath("$.campaigns[0].clicks").value(2))
                .andExpect(jsonPath("$.campaigns.length()").value(3));
    }

    @Test
    void campaignsRequireApiKey() throws Exception {
        String code = createLink("https://example.com/c2").get("code").asText();
        mvc.perform(get("/api/v1/links/" + code + "/campaigns")).andExpect(status().isUnauthorized());
    }

    @Test
    void overlongTagsAreTruncated() throws Exception {
        String code = createLink("https://example.com/c3").get("code").asText();
        mvc.perform(get("/" + code + "?utm_source=" + "x".repeat(500))).andExpect(status().isFound());
        mvc.perform(get("/api/v1/links/" + code + "/campaigns").header("X-API-Key", API_KEY))
                .andExpect(jsonPath("$.campaigns[0].source").value("x".repeat(100)));
    }
}
