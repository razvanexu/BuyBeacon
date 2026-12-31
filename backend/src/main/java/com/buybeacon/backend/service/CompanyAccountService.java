package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.AuthResponseDto;
import com.buybeacon.backend.entity.Company;
import com.buybeacon.backend.entity.CompanyAccount;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.CompanyAccountState;
import com.buybeacon.backend.repository.CompanyAccountRepository;
import com.buybeacon.backend.repository.CompanyPasswordLinkRepository;
import com.buybeacon.backend.repository.CompanyRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.concurrent.TimeUnit;

@Service
public class CompanyAccountService {

    static final Duration INVITATION_LIFETIME = Duration.ofDays(3);
    static final Duration RESET_LIFETIME = Duration.ofHours(1);
    private static final int TOKEN_BYTES = 32;
    private static final String PASSWORD_PAGE = "/firma/parola";

    private final CompanyRepository companyRepository;
    private final CompanyAccountRepository accountRepository;
    private final CompanyPasswordLinkRepository linkRepository;
    private final CredentialRules credentialRules;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final LoginAttemptLimiter loginAttemptLimiter;
    private final AppSettingsService settings;
    private final AccountEmailRequests emailRequests;
    private final AccountEmailDelivery delivery;
    private final Clock clock;
    private final String passwordPage;
    private final SecureRandom random = new SecureRandom();

    public CompanyAccountService(CompanyRepository companyRepository,
                                 CompanyAccountRepository accountRepository,
                                 CompanyPasswordLinkRepository linkRepository,
                                 CredentialRules credentialRules,
                                 PasswordEncoder passwordEncoder,
                                 JwtTokenService jwtTokenService,
                                 LoginAttemptLimiter loginAttemptLimiter,
                                 AppSettingsService settings,
                                 AccountEmailRequests emailRequests,
                                 AccountEmailDelivery delivery,
                                 Clock clock,
                                 @Value("${portal.url}") String portalUrl) {
        this.companyRepository = companyRepository;
        this.accountRepository = accountRepository;
        this.linkRepository = linkRepository;
        this.credentialRules = credentialRules;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.loginAttemptLimiter = loginAttemptLimiter;
        this.settings = settings;
        this.emailRequests = emailRequests;
        this.delivery = delivery;
        this.clock = clock;
        this.passwordPage = UriComponentsBuilder.fromUriString(portalUrl).path(PASSWORD_PAGE).toUriString();
    }

    @Transactional
    public void requestLink(String email, String ip) {
        requireEmails();
        String normalized = credentialRules.validateEmail(email);
        if (!emailRequests.tryAcquire(EmailPurpose.COMPANY_LINK, normalized, ip)) {
            return;
        }
        accountRepository.findCompanyId(normalized)
                .flatMap(companyRepository::findByIdForUpdate)
                .flatMap(company -> accountRepository.findByEmail(normalized))
                .filter(this::canLogIn)
                .ifPresent(account -> delivery.sendAfterCommit(account.getEmail(), newLink(account)));
    }

    @Transactional
    public AuthResponseDto setPassword(String token, String password) {
        credentialRules.validatePassword(password);
        String tokenHash = hash(token == null ? "" : token);
        long accountId = linkRepository.findAccountId(tokenHash, clock.instant()).orElseThrow(this::invalidLink);
        String passwordHash = passwordEncoder.encode(password);

        CompanyAccount account = lockEnabledAccount(accountId);
        if (!linkRepository.delete(tokenHash)) {
            throw invalidLink();
        }
        boolean isChange = account.hasPassword();
        changePassword(account, passwordHash);
        if (isChange) {
            delivery.sendAfterCommit(account.getEmail(), AccountEmails.passwordChanged());
        }
        return jwtTokenService.issueToken(account);
    }

    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    @Transactional
    public void deleteExpiredLinks() {
        linkRepository.deleteExpired(clock.instant());
    }

    private void requireEmails() {
        if (!settings.accountEmailsEnabled()) {
            throw new ApiException(ErrorCode.FEATURE_DISABLED);
        }
        if (!delivery.isConfigured()) {
            throw new ApiException(ErrorCode.EMAIL_UNAVAILABLE);
        }
    }

    void create(CompanyAccount account) {
        if (account.hasPassword()) {
            checkUnused(account.getEmail());
            save(account);
            return;
        }
        requireEmails();
        checkUnused(account.getEmail());
        save(account);
        sendLink(account);
    }

    void changeEmail(CompanyAccount account, String email) {
        String normalized = credentialRules.validateEmail(email);
        if (normalized.equals(account.getEmail())) {
            return;
        }
        requireEmails();
        checkUnused(normalized);
        account.changeEmail(normalized);
        save(account);
        linkRepository.deleteAll(account.getId());
        if (canLogIn(account)) {
            sendLink(account);
        }
    }

    void changePassword(CompanyAccount account, String passwordHash) {
        account.changePassword(passwordHash);
        linkRepository.deleteAll(account.getId());
        loginAttemptLimiter.clearAccountAfterCommit(account.getEmail(), PasswordCheck.COMPANY_LOGIN);
    }

    void sendLinkAgain(CompanyAccount account) {
        requireEmails();
        if (!canLogIn(account)) {
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED);
        }
        if (!emailRequests.tryAcquire(EmailPurpose.COMPANY_LINK, account.getEmail())) {
            throw new ApiException(ErrorCode.TOO_MANY_ATTEMPTS);
        }
        sendLink(account);
    }

    private void sendLink(CompanyAccount account) {
        delivery.send(account.getEmail(), newLink(account));
    }

    private AccountEmails newLink(CompanyAccount account) {
        String token = newToken();
        String url = passwordPage + "#" + token;
        Duration lifetime = account.hasPassword() ? RESET_LIFETIME : INVITATION_LIFETIME;
        linkRepository.save(hash(token), account.getId(), clock.instant().plus(lifetime));
        return account.hasPassword()
                ? AccountEmails.companyPasswordReset(url)
                : AccountEmails.companyInvitation(account.getCompany().getName(), account.getRole(), url);
    }

    private boolean canLogIn(CompanyAccount account) {
        return account.isEnabled() && account.getCompany().isEnabled();
    }

    private void checkUnused(String email) {
        if (accountRepository.existsByEmail(email)) {
            throw new ApiException(ErrorCode.EMAIL_ALREADY_USED);
        }
    }

    private void save(CompanyAccount account) {
        try {
            accountRepository.saveAndFlush(account);
        } catch (DataIntegrityViolationException e) {
            if (!UniqueKeys.isViolated(e, UniqueKeys.COMPANY_EMAIL)) {
                throw e;
            }
            throw new ApiException(ErrorCode.EMAIL_ALREADY_USED);
        }
    }

    private CompanyAccount lockEnabledAccount(long accountId) {
        accountRepository.findState(accountId)
                .map(CompanyAccountState::companyId)
                .flatMap(companyRepository::findByIdForUpdate)
                .filter(Company::isEnabled)
                .orElseThrow(this::invalidLink);
        return accountRepository.findById(accountId)
                .filter(CompanyAccount::isEnabled)
                .orElseThrow(this::invalidLink);
    }

    private String newToken() {
        byte[] token = new byte[TOKEN_BYTES];
        random.nextBytes(token);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(token);
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is missing", e);
        }
    }

    private ApiException invalidLink() {
        return new ApiException(ErrorCode.INVALID_LINK);
    }
}
