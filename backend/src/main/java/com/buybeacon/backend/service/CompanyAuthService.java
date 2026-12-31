package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.AuthResponseDto;
import com.buybeacon.backend.dto.CompanyProfileDto;
import com.buybeacon.backend.entity.CompanyAccount;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.repository.CompanyAccountRepository;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class CompanyAuthService {

    private final CompanyAccountRepository accountRepository;
    private final CredentialRules credentialRules;
    private final JwtTokenService jwtTokenService;
    private final LoginAttemptLimiter loginAttemptLimiter;

    public CompanyAuthService(CompanyAccountRepository accountRepository,
                              CredentialRules credentialRules,
                              JwtTokenService jwtTokenService,
                              LoginAttemptLimiter loginAttemptLimiter) {
        this.accountRepository = accountRepository;
        this.credentialRules = credentialRules;
        this.jwtTokenService = jwtTokenService;
        this.loginAttemptLimiter = loginAttemptLimiter;
    }

    public AuthResponseDto login(String email, String password, String clientIp) {
        if (email == null || email.isBlank() || password == null || password.isEmpty()) {
            throw new ApiException(ErrorCode.CREDENTIALS_REQUIRED);
        }
        if (email.length() > CredentialRules.MAX_EMAIL_LENGTH) {
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS);
        }
        if (!loginAttemptLimiter.tryAcquire(PasswordCheck.COMPANY_LOGIN, email, clientIp)) {
            throw new ApiException(ErrorCode.TOO_MANY_ATTEMPTS);
        }
        CompanyAccount account = findByCredentials(email, password)
                .orElseThrow(() -> new ApiException(ErrorCode.INVALID_CREDENTIALS));
        loginAttemptLimiter.reset(PasswordCheck.COMPANY_LOGIN, email, clientIp);
        if (!account.isEnabled() || !account.getCompany().isEnabled()) {
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED);
        }
        return jwtTokenService.issueToken(account);
    }

    public CompanyProfileDto getProfile(long accountId) {
        return accountRepository.findById(accountId)
                .map(CompanyProfileDto::from)
                .orElseThrow(() -> new ApiException(ErrorCode.LOGIN_REQUIRED));
    }

    private Optional<CompanyAccount> findByCredentials(String email, String password) {
        Optional<CompanyAccount> account = credentialRules.normalizeEmail(email)
                .flatMap(accountRepository::findByEmail)
                .filter(CompanyAccount::hasPassword);
        String hash = account.map(CompanyAccount::getPasswordHash).orElse(credentialRules.unknownAccountHash());
        boolean passwordMatches = credentialRules.matches(password, hash);
        return account.filter(found -> passwordMatches);
    }
}
