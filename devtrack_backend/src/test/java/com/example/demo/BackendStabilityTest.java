package com.example.demo;

import com.example.demo.exception.ExternalServiceException;
import com.example.demo.model.*;
import com.example.demo.repository.*;
import com.example.demo.service.AiQuotaService;
import com.example.demo.service.GrokService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BackendStabilityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DsaTopicRepository dsaTopicRepository;

    @Autowired
    private InternshipRepository internshipRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private ResumeHistoryRepository resumeHistoryRepository;

    @Autowired
    private MockInterviewSessionRepository sessionRepository;

    @Autowired
    private MockInterviewRoundRepository roundRepository;

    @Autowired
    private AiUsageDailyRepository aiUsageDailyRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private AiQuotaService aiQuotaService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private GrokService grokService;

    private User alice;
    private User bob;
    private String aliceToken;
    private String bobToken;

    @BeforeEach
    void setUp() throws Exception {
        roundRepository.deleteAll();
        sessionRepository.deleteAll();
        resumeHistoryRepository.deleteAll();
        aiUsageDailyRepository.deleteAll();
        notificationRepository.deleteAll();
        dsaTopicRepository.deleteAll();
        internshipRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        userRepository.deleteAll();

        alice = userRepository.save(new User("Alice", "alice2@example.com", passwordEncoder.encode("StrongPass123!")));
        bob = userRepository.save(new User("Bob", "bob@example.com", passwordEncoder.encode("StrongPass123!")));

        aliceToken = loginToken("alice2@example.com", "StrongPass123!", "10.1.0.1");
        bobToken = loginToken("bob@example.com", "StrongPass123!", "10.1.0.2");
    }

    @Test
    void actuatorLivenessProbeIsAccessible() throws Exception {
        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void requestIdHeaderIsPropagatedAndConsistentErrorFormatReturned() throws Exception {
        MvcResult res = mockMvc.perform(get("/api/ai/interview-history/999999")
                        .header("Authorization", "Bearer " + aliceToken)
                        .header("X-Request-Id", "req-test-123"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("X-Request-Id", "req-test-123"))
                .andReturn();

        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        assertThat(json.get("status").asInt()).isEqualTo(404);
        assertThat(json.get("error").asText()).isEqualTo("not_found");
        assertThat(json.get("requestId").asText()).isEqualTo("req-test-123");
        assertThat(json.toString()).doesNotContain("java.lang.");
    }

    @Test
    void listEndpointsArePaginatedAndBatchLoadInterviewRoundsWithoutLazyError() throws Exception {
        for (int i = 1; i <= 3; i++) {
            DsaTopic t = new DsaTopic();
            t.setUser(alice);
            t.setTopicName("Problem " + i);
            t.setCategory(DsaCategory.ARRAYS);
            t.setDifficulty(DsaDifficulty.EASY);
            dsaTopicRepository.save(t);
        }

        MockInterviewSession session = sessionRepository.save(MockInterviewSession.builder()
                .user(alice).topic("Trees").difficulty("Medium").build());
        roundRepository.save(MockInterviewRound.builder()
                .session(session).roundNumber(1).question("Q1").userAnswer("A1").feedback("F1").build());

        mockMvc.perform(get("/api/dsa?page=0&size=2")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.hasNext").value(true));

        mockMvc.perform(get("/api/ai/interview-history?page=0&size=10")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].rounds.length()").value(1))
                .andExpect(jsonPath("$.content[0].rounds[0].question").value("Q1"));
    }

    @Test
    void aiFailureDoesNotSaveHistoryAndRefundsQuota() throws Exception {
        when(grokService.generateResumeBullets(anyString(), anyString(), any()))
                .thenThrow(new ExternalServiceException(
                        HttpStatus.BAD_GATEWAY, "ai_upstream_error", "AI service failed to respond."));

        mockMvc.perform(post("/api/ai/resume-bullets")
                        .header("Authorization", "Bearer " + aliceToken)
                        .header("X-Forwarded-For", "10.2.0.1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"Backend Intern\",\"experience\":\"Built REST APIs\"}"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error").value("ai_upstream_error"));

        assertThat(resumeHistoryRepository.count()).isZero();
        assertThat(aiQuotaService.getUsedToday(alice.getId())).isZero();

        when(grokService.generateInterviewQuestion(anyString(), anyString()))
                .thenThrow(new ExternalServiceException(
                        HttpStatus.GATEWAY_TIMEOUT, "ai_timeout", "AI timed out."));

        mockMvc.perform(post("/api/ai/interview/start")
                        .header("Authorization", "Bearer " + aliceToken)
                        .header("X-Forwarded-For", "10.2.0.2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topic\":\"Graphs\",\"difficulty\":\"Medium\"}"))
                .andExpect(status().isGatewayTimeout());

        assertThat(sessionRepository.count()).isZero();
        assertThat(aiQuotaService.getUsedToday(alice.getId())).isZero();
    }

    @Test
    void dailyAiQuotaReturns429WhenExceeded() throws Exception {
        int limit = aiQuotaService.getDailyQuota();
        aiUsageDailyRepository.save(new AiUsageDaily(alice, LocalDate.now(java.time.ZoneOffset.UTC), limit));

        mockMvc.perform(post("/api/ai/resume-bullets")
                        .header("Authorization", "Bearer " + aliceToken)
                        .header("X-Forwarded-For", "10.3.0.1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"Backend Intern\",\"experience\":\"Built REST APIs\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Daily AI limit reached")));
    }

    @Test
    void markAllNotificationsReadUsesBulkUpdateAndEnforcesOwnership() throws Exception {
        Notification n1 = notificationRepository.save(new Notification(alice, "A1", "Msg1"));
        notificationRepository.save(new Notification(alice, "A2", "Msg2"));
        Notification b1 = notificationRepository.save(new Notification(bob, "B1", "MsgB"));

        // Bob cannot mark Alice's notification read
        mockMvc.perform(put("/api/notifications/" + n1.getId() + "/read")
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isForbidden());

        // Alice marks all read
        mockMvc.perform(put("/api/notifications/read-all")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk());

        assertThat(notificationRepository.countByUserIdAndIsReadFalse(alice.getId())).isZero();
        assertThat(notificationRepository.findById(b1.getId()).orElseThrow().isRead()).isFalse();
    }

    @Test
    void syncProfileRejectsInvalidUsernameFormat() throws Exception {
        mockMvc.perform(post("/api/dsa/sync")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"platform\":\"LEETCODE\",\"username\":\"bad/../user?x=1\",\"importProblems\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("bad_request"));
    }

    private String loginToken(String email, String password, String ip) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Forwarded-For", ip)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }
}
