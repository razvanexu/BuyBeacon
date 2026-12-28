package com.buybeacon.backend.service;

import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

@Component
public class CredentialRules {

    static final int MAX_EMAIL_LENGTH = 255;

    private static final Pattern EMAIL_PATTERN = Pattern.compile("[^\\s@\\p{Cntrl}\\p{Cs}]+@[^\\s@\\p{Cntrl}\\p{Cs}]+\\.[^\\s@\\p{Cntrl}\\p{Cs}]+");
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_PASSWORD_BYTES = 72;

    private final PasswordEncoder passwordEncoder;
    private final String unknownAccountHash;

    public CredentialRules(PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;
        this.unknownAccountHash = passwordEncoder.encode("unknown-user");
    }

    public Optional<String> normalizeEmail(String email) {
        return Optional.ofNullable(email)
                .map(value -> value.trim().toLowerCase(Locale.ROOT))
                .filter(value -> value.length() <= MAX_EMAIL_LENGTH && EMAIL_PATTERN.matcher(value).matches());
    }

    public String validateEmail(String email) {
        return normalizeEmail(email).orElseThrow(() -> new ApiException(ErrorCode.INVALID_EMAIL));
    }

    public void validatePassword(String password) {
        if (password == null || password.isBlank() || password.length() < MIN_PASSWORD_LENGTH) {
            throw new ApiException(ErrorCode.PASSWORD_TOO_SHORT);
        }
        if (exceedsBcryptLimit(password)) {
            throw new ApiException(ErrorCode.PASSWORD_TOO_LONG);
        }
    }

    public boolean matches(String password, String hash) {
        return password != null && !exceedsBcryptLimit(password) && passwordEncoder.matches(password, hash);
    }

    public String unknownAccountHash() {
        return unknownAccountHash;
    }

    private boolean exceedsBcryptLimit(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES;
    }
}
