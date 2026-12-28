package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.AuthResponseDto;
import com.buybeacon.backend.config.JwtProperties;
import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.AccountCodePurpose;
import com.buybeacon.backend.model.UserRole;
import com.buybeacon.backend.repository.AccountCodeRepository;
import com.buybeacon.backend.repository.AccountCodeRepository.AccountCode;
import com.buybeacon.backend.repository.AccountCodeRepository.Code;
import com.buybeacon.backend.repository.AccountCodeRepository.PendingRegistration;
import com.buybeacon.backend.repository.UserRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

@Service
public class AccountEmailService {

    private static final Duration CODE_LIFETIME = Duration.ofMinutes(15);
    private static final int MAX_ATTEMPTS = 5;

    private final AccountService accounts;
    private final AppSettingsService settings;
    private final AccountCodeRepository codes;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtTokenService tokens;
    private final CodeRequestLimiter requests;
    private final LoginAttemptLimiter loginAttempts;
    private final AccountEmailDelivery delivery;
    private final Clock clock;
    private final CredentialRules credentialRules;
    private final SecretKeySpec emailRateKey;
    private final SecureRandom random = new SecureRandom();

    public AccountEmailService(AccountService accounts, AppSettingsService settings,
                               AccountCodeRepository codes, UserRepository users, PasswordEncoder encoder,
                               JwtTokenService tokens, CodeRequestLimiter requests, LoginAttemptLimiter loginAttempts,
                               AccountEmailDelivery delivery, Clock clock, JwtProperties jwtProperties,
                               CredentialRules credentialRules) {
        this.accounts = accounts;
        this.settings = settings;
        this.codes = codes;
        this.users = users;
        this.encoder = encoder;
        this.tokens = tokens;
        this.requests = requests;
        this.loginAttempts = loginAttempts;
        this.delivery = delivery;
        this.clock = clock;
        this.credentialRules = credentialRules;
        this.emailRateKey = new SecretKeySpec(jwtProperties.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    public boolean isEnabled() {
        return settings.accountEmailsEnabled();
    }

    @Transactional(noRollbackFor = ApiException.class)
    public void register(String email, String password, String ip) {
        requireEnabled();
        String normalized = accounts.validateRegistration(email, password);
        acquireRequest(normalized, ip);
        String code = generateCode();
        Code challenge = newCode(code);
        String passwordHash = encoder.encode(password);
        if (accounts.findByEmail(normalized).isPresent()) {
            delivery.send(normalized, AccountEmails.alreadyRegistered());
            return;
        }
        codes.savePending(normalized, passwordHash, challenge);
        delivery.send(normalized, AccountEmails.registration(code));
    }

    @Transactional(noRollbackFor = ApiException.class)
    public void resendRegistration(String email, String ip) {
        requireEnabled();
        String normalized = accounts.validateEmailAddress(email);
        acquireRequest(normalized, ip);
        Optional<PendingRegistration> pending = codes.pending(normalized, true);
        if (pending.isEmpty() || accounts.findByEmail(normalized).isPresent()) {
            return;
        }
        String code = generateCode();
        codes.savePending(normalized, pending.get().passwordHash(), newCode(code));
        delivery.send(normalized, AccountEmails.registration(code));
    }

    public boolean pendingPasswordMatches(String email, String password) {
        if (!isEnabled() || password == null || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            return false;
        }
        return credentialRules.normalizeEmail(email)
                .flatMap(normalized -> codes.pending(normalized, false))
                .filter(pending -> encoder.matches(password, pending.passwordHash())).isPresent();
    }

    @Transactional(noRollbackFor = ApiException.class)
    public AuthResponseDto confirmRegistration(String email, String code) {
        requireEnabled();
        String normalized = accounts.validateEmailAddress(email);
        PendingRegistration pending = codes.pending(normalized, true).orElseThrow(this::invalidCode);
        verify(code, pending.code(), () -> codes.failPending(normalized));
        if (accounts.findByEmail(normalized).isPresent()) {
            codes.deletePending(normalized);
            throw invalidCode();
        }
        User user = accounts.createWithHash(normalized, pending.passwordHash(), UserRole.USER);
        codes.deletePending(normalized);
        return tokens.issueToken(user);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public void requestReset(String email, String ip) {
        requireEnabled();
        String normalized = accounts.validateEmailAddress(email);
        if (!allowRequest(normalized, ip)) {
            return;
        }
        String code = generateCode();
        Code challenge = newCode(code);
        accounts.findByEmail(normalized).flatMap(user -> users.findByIdForUpdate(user.getId()))
                .filter(User::isEnabled).ifPresent(user -> {
                    codes.saveAccountCode(user.getId(), AccountCodePurpose.RESET,
                            user.getTokenVersion(), null, challenge);
                    delivery.sendAfterCommit(normalized, AccountEmails.reset(code));
                });
    }

    @Transactional(noRollbackFor = ApiException.class)
    public AuthResponseDto confirmReset(String email, String code, String newPassword) {
        requireEnabled();
        String normalized = accounts.validateEmailAddress(email);
        accounts.validatePassword(newPassword);
        User user = accounts.findByEmail(normalized).flatMap(found -> users.findByIdForUpdate(found.getId()))
                .filter(User::isEnabled).orElseThrow(this::invalidCode);
        verifyAccountCode(user, AccountCodePurpose.RESET, code);
        return applyPassword(user, encoder.encode(newPassword));
    }

    @Transactional(noRollbackFor = ApiException.class)
    public void requestPasswordChange(long userId, String currentPassword, String newPassword, String ip) {
        requireEnabled();
        accounts.validateNewPassword(currentPassword, newPassword);
        User user = enabledUserForUpdate(userId);
        if (!loginAttempts.tryAcquire(PasswordCheck.PASSWORD_CHANGE, user.getEmail(), ip)) {
            throw new ApiException(ErrorCode.TOO_MANY_ATTEMPTS);
        }
        if (accounts.findByCredentials(user.getEmail(), currentPassword).isEmpty()) {
            throw new ApiException(ErrorCode.WRONG_CURRENT_PASSWORD);
        }
        loginAttempts.reset(PasswordCheck.PASSWORD_CHANGE, user.getEmail(), ip);
        acquireRequest(user.getEmail(), ip);
        String code = generateCode();
        codes.saveAccountCode(userId, AccountCodePurpose.CHANGE_PASSWORD,
                user.getTokenVersion(), encoder.encode(newPassword), newCode(code));
        delivery.send(user.getEmail(), AccountEmails.change(code));
    }

    @Transactional(noRollbackFor = ApiException.class)
    public AuthResponseDto confirmPasswordChange(long userId, String code) {
        requireEnabled();
        User user = enabledUserForUpdate(userId);
        AccountCode challenge = verifyAccountCode(user, AccountCodePurpose.CHANGE_PASSWORD, code);
        return applyPassword(user, challenge.passwordHash());
    }

    @Scheduled(fixedDelay = 60000)
    @Transactional
    public void deleteExpiredCodes() {
        codes.deleteExpired(clock.instant());
    }

    private AccountCode verifyAccountCode(User user, AccountCodePurpose purpose, String suppliedCode) {
        AccountCode challenge = codes.accountCode(user.getId(), purpose).orElseThrow(this::invalidCode);
        if (challenge.tokenVersion() != user.getTokenVersion()) {
            throw invalidCode();
        }
        verify(suppliedCode, challenge.code(), () -> codes.failAccountCode(user.getId(), purpose));
        return challenge;
    }

    private AuthResponseDto applyPassword(User user, String passwordHash) {
        if (users.updatePassword(user.getId(), user.getTokenVersion(), passwordHash) != 1) {
            throw new ApiException(ErrorCode.LOGIN_REQUIRED);
        }
        codes.deleteAccountCodes(user.getId());
        loginAttempts.clearAccountAfterCommit(user.getEmail(), PasswordCheck.LOGIN, PasswordCheck.PASSWORD_CHANGE);
        User updated = users.findById(user.getId()).orElseThrow(() -> new ApiException(ErrorCode.LOGIN_REQUIRED));
        AuthResponseDto response = tokens.issueToken(updated);
        delivery.sendAfterCommit(updated.getEmail(), AccountEmails.passwordChanged());
        return response;
    }

    private User enabledUserForUpdate(long userId) {
        return users.findByIdForUpdate(userId).filter(User::isEnabled)
                .orElseThrow(() -> new ApiException(ErrorCode.LOGIN_REQUIRED));
    }

    private void verify(String suppliedCode, Code challenge, Runnable failedAttempt) {
        if (!clock.instant().isBefore(challenge.expiresAt())) {
            throw new ApiException(ErrorCode.CODE_EXPIRED);
        }
        if (challenge.attempts() >= MAX_ATTEMPTS) {
            throw invalidCode();
        }
        if (suppliedCode == null || !suppliedCode.matches("[0-9]{6}") || !encoder.matches(suppliedCode, challenge.hash())) {
            failedAttempt.run();
            throw invalidCode();
        }
    }

    private void acquireRequest(String email, String ip) {
        if (!allowRequest(email, ip)) {
            throw new ApiException(ErrorCode.TOO_MANY_ATTEMPTS);
        }
    }

    private boolean allowRequest(String email, String ip) {
        return requests.tryAcquire(email, ip) && codes.recordRequest(emailKey(email), clock.instant());
    }

    private String emailKey(String email) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(emailRateKey);
            return HexFormat.of().formatHex(mac.doFinal(("account-email-rate:" + email).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot hash email rate-limit key", e);
        }
    }

    private void requireEnabled() {
        if (!isEnabled()) {
            throw new ApiException(ErrorCode.FEATURE_DISABLED);
        }
    }

    private String generateCode() {
        return String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
    }

    private Code newCode(String code) {
        Instant now = clock.instant();
        return new Code(encoder.encode(code), 0, now.plus(CODE_LIFETIME), now);
    }

    private ApiException invalidCode() {
        return new ApiException(ErrorCode.INVALID_CODE);
    }
}
