package com.demo.ranktracker;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("demo")
class DemoProfileTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void loadsDemoDataAndRendersDashboardEndToEnd() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("RankPulse")))
                .andExpect(content().string(containsString("embarkx.com")))
                .andExpect(content().string(containsString("spring boot tutorial")))
                .andExpect(content().string(containsString("entered the top 10")))
                .andExpect(content().string(containsString("baeldung.com")))
                .andExpect(content().string(containsString("spring.io")));

        mockMvc.perform(get("/favicon.svg"))
                .andExpect(status().isOk());
    }
}
