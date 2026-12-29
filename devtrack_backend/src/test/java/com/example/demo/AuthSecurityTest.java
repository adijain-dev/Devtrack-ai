package com.example.demo;

import com.example.demo.model.Notification;
import com.example.demo.model.User;
import com.example.demo.repository.NotificationRepository;
import com.example.demo.repository.RefreshTokenRepository;
import com.example.demo.repository.UserRepository;
import com.example.demo.security.JwtUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User testUser;

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        userRepository.deleteAll();

        testUser = new User("Alice Dev", "alice@example.com", passwordEncoder.encode("StrongPass123!"));
        testUser = userRepository.save(testUser);
    }

    @Test
    void protectedAuthEndpointsRequireJwt() throws Exception {
        mockMvc.perform(get("/api/auth/profile"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(put("/api/auth/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hacker\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(put("/api/auth/change-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"StrongPass123!\",\"newPassword\":\"NewPass123!\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/logout-all"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void forgotPasswordDoesNotLeakResetCodeAndStoresHash() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"alice@example.com\"}"))
                .andExpect(status().isOk())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertThat(body).doesNotContainIgnoringCase("code:");
        assertThat(body).doesNotMatch(".*\\b\\d{6}\\b.*");

        User reloaded = userRepository.findByEmail("alice@example.com").orElseThrow();
        assertThat(reloaded.getResetPasswordToken()).isNotNull();
        // Stored as BCrypt hash, never a plaintext 6-digit code
        assertThat(reloaded.getResetPasswordToken()).startsWith("$2");
        assertThat(reloaded.getResetPasswordAttempts()).isZero();
    }

    @Test
    void resetPasswordInvalidatesCodeAfterFiveFailedAttempts() throws Exception {
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"alice@example.com\"}"))
                .andExpect(status().isOk());

        // Attempt 5 wrong codes (rate limit is 5/min per IP, so all 5 hit controller)
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/reset-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .header("X-Forwarded-For", "10.0.0." + (i + 1))
                            .content("{\"email\":\"alice@example.com\",\"resetCode\":\"000000\",\"newPassword\":\"NewPass123!\"}"))
                    .andExpect(status().isBadRequest());
        }

        User reloaded = userRepository.findByEmail("alice@example.com").orElseThrow();
        assertThat(reloaded.getResetPasswordToken()).isNull();
        assertThat(reloaded.getResetPasswordAttempts()).isZero();
    }

    @Test
    void refreshTokenRotatesIsHashedSupportsMultipleDevicesAndLogout() throws Exception {
        String loginPayload = "{\"email\":\"alice@example.com\",\"password\":\"StrongPass123!\"}";

        // Device 1 login
        JsonNode login1 = loginJson(loginPayload, "Device-1", "10.0.1.1");
        String refresh1 = login1.get("refreshToken").asText();
        // Device 2 login
        JsonNode login2 = loginJson(loginPayload, "Device-2", "10.0.1.2");
        String refresh2 = login2.get("refreshToken").asText();

        assertThat(refreshTokenRepository.count()).isEqualTo(2);
        // Stored value must not equal raw refresh token
        assertThat(refreshTokenRepository.findByToken(refresh1)).isEmpty();

        // Rotate Device 1 token
        MvcResult refreshRes = mockMvc.perform(post("/api/auth/refreshtoken")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh1 + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode rotated = objectMapper.readTree(refreshRes.getResponse().getContentAsString());
        String newRefresh1 = rotated.get("refreshToken").asText();
        assertThat(newRefresh1).isNotEqualTo(refresh1);

        // Old Device 1 token must be rejected
        mockMvc.perform(post("/api/auth/refreshtoken")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh1 + "\"}"))
                .andExpect(status().isUnauthorized());

        // Device 1 logout does not revoke Device 2
        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + newRefresh1 + "\"}"))
                .andExpect(status().isOk());

        assertThat(refreshTokenRepository.count()).isEqualTo(1);

        // Device 2 token still works
        mockMvc.perform(post("/api/auth/refreshtoken")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh2 + "\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void notificationsEndpointReturnsDtoWithoutUserSecrets() throws Exception {
        notificationRepository.save(new Notification(testUser, "Test Title", "Test Body"));
        JsonNode login = loginJson("{\"email\":\"alice@example.com\",\"password\":\"StrongPass123!\"}", "JUnit", "10.0.2.1");
        String accessToken = login.get("token").asText();

        MvcResult result = mockMvc.perform(get("/api/notifications")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertThat(body).contains("Test Title");
        assertThat(body).doesNotContain("password");
        assertThat(body).doesNotContain("resetPasswordToken");
        assertThat(body).doesNotContain("alice@example.com");
    }

    @Test
    void aiExportPdfRejectsBlankPayloadWithValidation() throws Exception {
        JsonNode login = loginJson("{\"email\":\"alice@example.com\",\"password\":\"StrongPass123!\"}", "JUnit", "10.0.2.2");
        String accessToken = login.get("token").asText();

        mockMvc.perform(post("/api/ai/resume/export-pdf")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void jwtUtilsFailsStartupInProdWhenSecretMissing() {
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");
        JwtUtils jwtUtils = new JwtUtils(prodEnv);
        ReflectionTestUtils.setField(jwtUtils, "jwtSecret", "");

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(jwtUtils, "init"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
    }

    private JsonNode loginJson(String payload, String userAgent, String ip) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("User-Agent", userAgent)
                        .header("X-Forwarded-For", ip)
                        .content(payload))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
