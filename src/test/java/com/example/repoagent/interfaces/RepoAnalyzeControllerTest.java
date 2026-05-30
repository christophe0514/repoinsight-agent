package com.example.repoagent.interfaces;

import com.example.repoagent.application.RepoAnalyzeService;
import com.example.repoagent.dto.AnalyzeResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Map;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(RepoAnalyzeController.class)
@ActiveProfiles("test")
class RepoAnalyzeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private RepoAnalyzeService repoAnalyzeService;

    // --- SSE streaming endpoint ---

    @Test
    @DisplayName("SSE: should return 400 when githubUrl is missing")
    void sseShouldReturn400WhenUrlMissing() throws Exception {
        mockMvc.perform(post("/api/repos/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(repoAnalyzeService);
    }

    @Test
    @DisplayName("SSE: should return 400 when githubUrl is blank")
    void sseShouldReturn400WhenUrlBlank() throws Exception {
        mockMvc.perform(post("/api/repos/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"githubUrl": "   "}"""))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(repoAnalyzeService);
    }

    // Note: Testing SseEmitter with MockMvc has limited support for async dispatching.
    // SSE streaming behavior is best verified via integration test with a real HTTP client.

    // --- Sync fallback endpoint ---

    @Test
    @DisplayName("Sync: should return 200 with analysis report on valid request")
    void syncShouldAnalyzeSuccessfully() throws Exception {
        var response = new AnalyzeResponse(
                "spring-projects", "spring-boot", Instant.now(),
                Map.of("summary", Map.of("name", "spring-boot"))
        );
        when(repoAnalyzeService.analyze(anyString())).thenReturn(response);

        mockMvc.perform(post("/api/repos/analyze-sync")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"githubUrl": "https://github.com/spring-projects/spring-boot"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.owner").value("spring-projects"))
                .andExpect(jsonPath("$.data.repo").value("spring-boot"))
                .andExpect(jsonPath("$.data.report.summary.name").value("spring-boot"));
    }

    @Test
    @DisplayName("Sync: should return 400 when githubUrl is missing")
    void syncShouldReturn400WhenUrlMissing() throws Exception {
        mockMvc.perform(post("/api/repos/analyze-sync")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(repoAnalyzeService);
    }

    // --- Health ---

    @Test
    @DisplayName("Health: should return 200")
    void shouldReturnHealth() throws Exception {
        mockMvc.perform(get("/api/repos/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("UP"));
    }
}
