package com.example.shortener.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.shortener.support.ApiTestSupport;
import org.junit.jupiter.api.Test;

/** Regression test for BUG-142: link previews inflated click counts. */
class Bug142BotClicksIntegrationTest extends ApiTestSupport {

    private static final String BROWSER = "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_0) AppleWebKit/605.1.15 Safari/605.1.15";

    @Test
    void previewBotsAreRedirectedButNotCounted() throws Exception {
        String code = createLink("https://example.com/shared").get("code").asText();
        for (String ua : new String[] {"Slackbot-LinkExpanding 1.0", "facebookexternalhit/1.1", "Twitterbot/1.0"}) {
            mvc.perform(get("/" + code).header("User-Agent", ua)).andExpect(status().isFound());
        }
        mvc.perform(get("/" + code).header("User-Agent", BROWSER)).andExpect(status().isFound());

        mvc.perform(get("/api/v1/links/" + code + "/stats").header("X-API-Key", API_KEY))
                .andExpect(jsonPath("$.totalClicks").value(1));
    }
}
