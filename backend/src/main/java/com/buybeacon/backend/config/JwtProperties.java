package com.buybeacon.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

@ConfigurationProperties("auth.jwt")
public record JwtProperties(String secret, Duration expiration) {

    private static final int MIN_SECRET_BYTES = 32;

    public JwtProperties {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalArgumentException("JWT_SECRET must be set and have at least 32 bytes");
        }
        if (expiration == null || !expiration.isPositive()) {
            throw new IllegalArgumentException("JWT_EXPIRATION must be a positive duration");
        }
    }
}
