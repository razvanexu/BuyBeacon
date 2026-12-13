package com.buybeacon.backend.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtPropertiesTest {

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "only-31-bytes-long-secret-value")
    void rejectsAMissingOrShortSecret(String secret) {
        assertThatThrownBy(() -> new JwtProperties(secret, Duration.ofDays(7)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("JWT_SECRET");
    }

    @Test
    void rejectsANonPositiveExpiration() {
        assertThatThrownBy(() -> new JwtProperties("x".repeat(32), Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("JWT_EXPIRATION");
    }

    @Test
    void acceptsA32ByteSecret() {
        assertThatCode(() -> new JwtProperties("x".repeat(32), Duration.ofDays(7))).doesNotThrowAnyException();
    }
}
