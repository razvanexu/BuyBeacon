package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.AuthResponseDto;
import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.UserRole;
import org.springframework.stereotype.Service;

@Service
public class AuthServiceImp implements AuthService {

    private final AccountService accountService;
    private final JwtTokenService jwtTokenService;
    private final LoginAttemptLimiter loginAttemptLimiter;
    private final AccountEmailService accountEmails;

    public AuthServiceImp(AccountService accountService,
                          JwtTokenService jwtTokenService,
                          LoginAttemptLimiter loginAttemptLimiter,
                          AccountEmailService accountEmails) {
        this.accountService = accountService;
        this.jwtTokenService = jwtTokenService;
        this.loginAttemptLimiter = loginAttemptLimiter;
        this.accountEmails = accountEmails;
    }

    @Override
    public AuthResponseDto register(String email, String password) {
        return jwtTokenService.issueToken(accountService.create(email, password, UserRole.USER));
    }

    @Override
    public AuthResponseDto login(String email, String password, String clientIp) {
        if (email == null || email.isBlank() || password == null || password.isEmpty()) {
            throw new ApiException(ErrorCode.CREDENTIALS_REQUIRED);
        }
        if (email.length() > CredentialRules.MAX_EMAIL_LENGTH) {
            throw invalidCredentials();
        }
        countAttempt(PasswordCheck.LOGIN, email, clientIp);

        User user = accountService.findByCredentials(email, password).orElseGet(() -> {
            if (accountService.findByEmail(email).isEmpty() && accountEmails.pendingPasswordMatches(email, password)) {
                loginAttemptLimiter.reset(PasswordCheck.LOGIN, email, clientIp);
                throw new ApiException(ErrorCode.EMAIL_NOT_CONFIRMED);
            }
            throw invalidCredentials();
        });
        loginAttemptLimiter.reset(PasswordCheck.LOGIN, email, clientIp);
        if (!user.isEnabled()) {
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED);
        }
        return jwtTokenService.issueToken(user);
    }

    @Override
    public AuthResponseDto changePassword(long userId, String currentPassword, String newPassword, String clientIp) {
        accountService.validateNewPassword(currentPassword, newPassword);
        if (currentPassword == null || currentPassword.isEmpty()) {
            throw new ApiException(ErrorCode.WRONG_CURRENT_PASSWORD);
        }
        String email = accountService.findById(userId)
                .map(User::getEmail)
                .orElseThrow(() -> new ApiException(ErrorCode.LOGIN_REQUIRED));
        countAttempt(PasswordCheck.PASSWORD_CHANGE, email, clientIp);

        User user = accountService.changePassword(userId, currentPassword, newPassword);
        loginAttemptLimiter.clearAccount(email, PasswordCheck.LOGIN, PasswordCheck.PASSWORD_CHANGE);
        return jwtTokenService.issueToken(user);
    }

    private void countAttempt(PasswordCheck check, String email, String clientIp) {
        if (!loginAttemptLimiter.tryAcquire(check, email, clientIp)) {
            throw new ApiException(ErrorCode.TOO_MANY_ATTEMPTS);
        }
    }

    private ApiException invalidCredentials() {
        return new ApiException(ErrorCode.INVALID_CREDENTIALS);
    }
}
