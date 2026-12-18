package com.example.shortener.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.example.shortener.support.ApiTestSupport;
import org.junit.jupiter.api.Test;

class UniqueVisitorsIntegrationTest extends ApiTestSupport {

    @Test
    void countsDistinctVisitors() throws Exception {
        String code = createLink("https://example.com/uv").get("code").asText();
        String[][] visits = {{"198.51.100.1", "3"}, {"198.51.100.2", "1"}};
        for (String[] visit : visits) {
            for (int i = 0; i < Integer.parseInt(visit[1]); i++) {
                mvc.perform(get("/" + code).with(request -> {
                    request.setRemoteAddr(visit[0]);
                    return request;
                }));
            }
        }
        mvc.perform(get("/api/v1/links/" + code + "/stats").header("X-API-Key", API_KEY))
                .andExpect(jsonPath("$.totalClicks").value(4))
                .andExpect(jsonPath("$.uniqueVisitors").value(2));
    }

    @Test
    void zeroWithoutClicks() throws Exception {
        String code = createLink("https://example.com/uv0").get("code").asText();
        mvc.perform(get("/api/v1/links/" + code + "/stats").header("X-API-Key", API_KEY))
                .andExpect(jsonPath("$.uniqueVisitors").value(0));
    }
}
