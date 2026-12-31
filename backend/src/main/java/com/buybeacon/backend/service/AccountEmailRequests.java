package com.buybeacon.backend.service;

import com.buybeacon.backend.config.JwtProperties;
import com.buybeacon.backend.repository.AccountCodeRepository;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.util.HexFormat;

@Component
class AccountEmailRequests {

    private final CodeRequestLimiter limiter;
    private final AccountCodeRepository codes;
    private final Clock clock;
    private final SecretKeySpec key;

    AccountEmailRequests(CodeRequestLimiter limiter, AccountCodeRepository codes, Clock clock, JwtProperties jwtProperties) {
        this.limiter = limiter;
        this.codes = codes;
        this.clock = clock;
        this.key = new SecretKeySpec(jwtProperties.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    boolean tryAcquire(EmailPurpose purpose, String email, String ip) {
        return limiter.tryAcquire(purpose.keyOf(email), ip) && tryAcquire(purpose, email);
    }

    boolean tryAcquire(EmailPurpose purpose, String email) {
        return codes.recordRequest(hash(purpose.keyOf(email)), clock.instant());
    }

    private String hash(String emailKey) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal(emailKey.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot hash email rate-limit key", e);
        }
    }
}
