package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.repository.UserRepository;
import com.buybeacon.backend.service.AccountEmailService;
import com.buybeacon.backend.service.EmailSender;
import com.buybeacon.backend.service.LoginAttemptLimiter;
import com.buybeacon.backend.service.PasswordCheck;
import com.buybeacon.backend.service.WebSearchService;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.timeout;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AccountEmailIntegrationTest {

    private static final String PASSWORD = "parola-initiala";
    private static final String NEW_PASSWORD = "parola-noua";

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private UserRepository users;
    @Autowired private LoginAttemptLimiter loginAttemptLimiter;
    @Autowired private AccountEmailService accountEmails;
    @Autowired private TransactionTemplate transactionTemplate;
    @MockitoBean private EmailSender sender;
    @MockitoBean private WebSearchService webSearchService;
    @MockitoBean private GooglePlacesClient googlePlacesClient;

    private final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void enableEmails() {
        when(sender.isConfigured()).thenReturn(true);
        setEmails(true);
    }

    @AfterEach
    void cleanUp() {
        setEmails(false);
        for (String email : new String[]{"registration-code@example.com", "attempts-code@example.com",
                "expired-code@example.com", "reset-code@example.com", "change-code@example.com",
                "legacy-code@example.com", "failed-delivery-code@example.com", "duplicate-code@example.com"}) {
            jdbc.update("DELETE FROM pending_registrations WHERE email = ?", email);
            jdbc.update("DELETE FROM users WHERE email = ?", email);
        }
    }

    @Test
    void registrationRequiresConfirmationAndReturnsTokenOnlyAfterValidCode() throws Exception {
        String email = "registration-code@example.com";
        register(email).andExpect(status().isAccepted()).andExpect(content().string(""));
        assertThat(users.findByEmail(email)).isEmpty();
        String code = sentCode(email, "Confirmă contul BuyBeacon");
        assertThat(jdbc.queryForObject("SELECT code_hash FROM pending_registrations WHERE email = ?",
                String.class, email)).isNotEqualTo(code);

        login(email, PASSWORD).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("EMAIL_NOT_CONFIRMED"));
        login(email, "wrong-password").andExpect(status().isUnauthorized());
        login("a\0na@example.com", PASSWORD).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        postJson("/api/auth/register/confirm", Map.of("email", email, "code", code))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.token").isNotEmpty());
        assertThat(users.findByEmail(email)).isPresent();
        postJson("/api/auth/register/confirm", Map.of("email", email, "code", code))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_CODE"));
    }

    @Test
    void codeIsInvalidatedAfterFiveWrongAttempts() throws Exception {
        String email = "attempts-code@example.com";
        register(email).andExpect(status().isAccepted());
        String code = sentCode(email, "Confirmă contul BuyBeacon");
        String wrong = code.equals("000000") ? "000001" : "000000";
        for (int i = 0; i < 5; i++) {
            postJson("/api/auth/register/confirm", Map.of("email", email, "code", wrong))
                    .andExpect(status().isBadRequest());
        }
        postJson("/api/auth/register/confirm", Map.of("email", email, "code", code))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_CODE"));
        assertThat(users.findByEmail(email)).isEmpty();
    }

    @Test
    void expiredCodeAndImmediateResendAreRejected() throws Exception {
        String email = "expired-code@example.com";
        register(email).andExpect(status().isAccepted());
        String code = sentCode(email, "Confirmă contul BuyBeacon");
        postJson("/api/auth/register/resend", Map.of("email", email)).andExpect(status().isTooManyRequests());
        jdbc.update("UPDATE pending_registrations SET expires_at = CURRENT_TIMESTAMP - INTERVAL '1' MINUTE WHERE email = ?", email);
        postJson("/api/auth/register/confirm", Map.of("email", email, "code", code))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("CODE_EXPIRED"));
    }

    @Test
    void resetHasSameResponseForExistingAndUnknownEmailAndRevokesSessions() throws Exception {
        String email = "reset-code@example.com";
        String oldToken = createLegacyAccount(email);
        postJson("/api/auth/password-reset", Map.of("email", email))
                .andExpect(status().isAccepted()).andExpect(content().string(""));
        postJson("/api/auth/password-reset", Map.of("email", "unknown-reset@example.com"))
                .andExpect(status().isAccepted()).andExpect(content().string(""));
        String code = sentCode(email, "Resetează parola BuyBeacon");
        lockLogin(email);
        transactionTemplate.executeWithoutResult(status -> {
            accountEmails.confirmReset(email, code, NEW_PASSWORD);
            status.setRollbackOnly();
        });
        login(email, PASSWORD).andExpect(status().isTooManyRequests());
        postJson("/api/auth/password-reset/confirm", Map.of("email", email, "code", code, "newPassword", NEW_PASSWORD))
                .andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty());
        login(email, PASSWORD).andExpect(status().isUnauthorized());
        login(email, NEW_PASSWORD).andExpect(status().isOk());
        mvc.perform(put("/api/me/password").header("Authorization", "Bearer " + oldToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"000000\"}"))
                .andExpect(status().isUnauthorized());
        verify(sender, timeout(5000)).send(eq(email), eq("Parola contului BuyBeacon a fost schimbată"), anyString(), anyString());
    }

    @Test
    void passwordChangeRequiresCodeAndUsesPreviouslyValidatedNewPassword() throws Exception {
        String email = "change-code@example.com";
        String token = createLegacyAccount(email);
        lockLogin(email);
        login(email, PASSWORD).andExpect(status().isTooManyRequests());
        mvc.perform(post("/api/me/password/code").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("currentPassword", PASSWORD, "newPassword", NEW_PASSWORD))))
                .andExpect(status().isAccepted());
        String code = sentCode(email, "Confirmă schimbarea parolei BuyBeacon");
        mvc.perform(put("/api/me/password").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("code", code))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty());
        login(email, PASSWORD).andExpect(status().isUnauthorized());
        login(email, NEW_PASSWORD).andExpect(status().isOk());
        verify(sender, timeout(5000)).send(eq(email), eq("Parola contului BuyBeacon a fost schimbată"), anyString(), anyString());
    }

    @Test
    void failedRegistrationDeliveryLeavesPendingRegistration() throws Exception {
        String email = "failed-delivery-code@example.com";
        doThrow(new ApiException(ErrorCode.EMAIL_UNAVAILABLE))
                .when(sender).send(eq(email), anyString(), anyString(), anyString());
        register(email).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("EMAIL_UNAVAILABLE"));
        assertThat(users.findByEmail(email)).isEmpty();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM pending_registrations WHERE email = ?",
                Integer.class, email)).isEqualTo(1);
    }

    @Test
    void duplicateEmailReturnsAcceptedAndSendsAccountNotice() throws Exception {
        String email = "duplicate-code@example.com";
        createLegacyAccount(email);
        register(email).andExpect(status().isAccepted()).andExpect(content().string(""));
        verify(sender).send(eq(email), eq("Ai deja un cont BuyBeacon"), anyString(), anyString());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM pending_registrations WHERE email = ?",
                Integer.class, email)).isZero();
    }

    @Test
    void disabledFeatureKeepsLegacyRegistrationAndRejectsNewEndpoints() throws Exception {
        setEmails(false);
        mvc.perform(get("/api/auth/options")).andExpect(status().isOk())
                .andExpect(jsonPath("$.accountEmailsEnabled").value(false));
        register("legacy-code@example.com").andExpect(status().isCreated()).andExpect(jsonPath("$.token").isNotEmpty());
        postJson("/api/auth/password-reset", Map.of("email", "legacy-code@example.com"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FEATURE_DISABLED"));
        postJson("/api/auth/register/confirm", Map.of("email", "legacy-code@example.com", "code", "000000"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FEATURE_DISABLED"));
    }

    private String createLegacyAccount(String email) throws Exception {
        setEmails(false);
        String body = register(email).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        setEmails(true);
        return json.readTree(body).get("token").asString();
    }

    private void setEmails(boolean enabled) {
        jdbc.update("UPDATE app_settings SET setting_value = ? WHERE setting_key = 'account.emails-enabled'",
                Boolean.toString(enabled));
    }

    private ResultActions register(String email) throws Exception {
        return postJson("/api/auth/register", Map.of("email", email, "password", PASSWORD));
    }

    private ResultActions login(String email, String password) throws Exception {
        return postJson("/api/auth/login", Map.of("email", email, "password", password));
    }

    private void lockLogin(String email) {
        int client = 0;
        while (loginAttemptLimiter.tryAcquire(PasswordCheck.LOGIN, email, "lock-" + client)) {
            client++;
        }
    }

    private ResultActions postJson(String path, Map<String, String> fields) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(fields)));
    }

    private String sentCode(String email, String subject) {
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(sender, timeout(5000)).send(eq(email), eq(subject), text.capture(), anyString());
        var matcher = Pattern.compile("\\n\\n([0-9]{6})\\n\\n").matcher(text.getValue());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }
}
