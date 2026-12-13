package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.AuthResponseDto;
import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.model.UserRole;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class AuthServiceImp implements AuthService {

    private static final int MAX_EMAIL_LENGTH = 255;

    private final AccountService accountService;
    private final JwtTokenService jwtTokenService;
    private final LoginAttemptLimiter loginAttemptLimiter;

    public AuthServiceImp(AccountService accountService,
                          JwtTokenService jwtTokenService,
                          LoginAttemptLimiter loginAttemptLimiter) {
        this.accountService = accountService;
        this.jwtTokenService = jwtTokenService;
        this.loginAttemptLimiter = loginAttemptLimiter;
    }

    @Override
    public AuthResponseDto register(String email, String password) {
        return jwtTokenService.issueToken(accountService.create(email, password, UserRole.USER));
    }

    @Override
    public AuthResponseDto login(String email, String password, String clientIp) {
        if (email == null || email.isBlank() || password == null || password.isEmpty()) {
            throw new ApiException("Email and password are required.", HttpStatus.BAD_REQUEST);
        }
        if (email.length() > MAX_EMAIL_LENGTH) {
            throw invalidCredentials();
        }
        if (!loginAttemptLimiter.tryAcquire(email, clientIp)) {
            throw new ApiException("Too many login attempts. Try again later.", HttpStatus.TOO_MANY_REQUESTS);
        }

        User user = accountService.findByCredentials(email, password).orElseThrow(this::invalidCredentials);
        loginAttemptLimiter.reset(email, clientIp);
        return jwtTokenService.issueToken(user);
    }

    private ApiException invalidCredentials() {
        return new ApiException("Invalid email or password.", HttpStatus.UNAUTHORIZED);
    }
}
