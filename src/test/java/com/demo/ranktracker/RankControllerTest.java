package com.demo.ranktracker;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RankController.class)
class RankControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RankService rankService;

    @Test
    void rendersDashboardWithRowsAndCompetitors() throws Exception {
        LocalDate today = LocalDate.now();
        RankService.DashboardData data = new RankService.DashboardData(
                "baeldung.com",
                List.of("baeldung.com", "spring.io"),
                List.of(new RankService.KeywordRow(
                        "java streams",
                        6,
                        "▲ 2",
                        "entered the top 10 (#8 → #6)",
                        List.of(new RankService.CompetitorRank("spring.io", 2, "")))),
                List.of("spring.io"),
                List.of(today),
                Map.of("java streams", List.of(6)),
                "",
                "desktop");

        when(rankService.buildDashboard(null)).thenReturn(data);

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("RankPulse")))
                .andExpect(content().string(containsString("favicon.svg")))
                .andExpect(content().string(containsString("baeldung.com")))
                .andExpect(content().string(containsString("java streams")))
                .andExpect(content().string(containsString("#6")))
                .andExpect(content().string(containsString("spring.io")));
    }

    @Test
    void handlesAddAndDeleteKeywordRedirects() throws Exception {
        when(rankService.trackKeyword("baeldung.com", "java streams", null)).thenReturn("baeldung.com");
        when(rankService.deleteKeyword("baeldung.com", "java streams")).thenReturn("baeldung.com");

        mockMvc.perform(post("/keywords")
                        .param("domain", "baeldung.com")
                        .param("keyword", "java streams"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/?domain=baeldung.com"));

        mockMvc.perform(post("/keywords/delete")
                        .param("domain", "baeldung.com")
                        .param("keyword", "java streams"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/?domain=baeldung.com"));

        verify(rankService).deleteKeyword("baeldung.com", "java streams");
    }

    @Test
    void surfacesSearchApiErrorAsFlashMessage() throws Exception {
        when(rankService.getDefaultDomain()).thenReturn("baeldung.com");
        when(rankService.trackKeyword(any(), any(), any()))
                .thenThrow(new SearchApiException("Invalid SearchApi key"));

        mockMvc.perform(post("/keywords")
                        .param("domain", "baeldung.com")
                        .param("keyword", "java"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/?domain=baeldung.com"))
                .andExpect(flash().attribute("error", "Invalid SearchApi key"));
    }
}
