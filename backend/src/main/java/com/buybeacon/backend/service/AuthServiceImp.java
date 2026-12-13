package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.AuthResponseDto;
import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.model.UserRole;
import com.buybeacon.backend.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class AuthServiceImp implements AuthService {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
    private static final int MAX_EMAIL_LENGTH = 255;
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_PASSWORD_BYTES = 72;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final Clock clock;
    private final String unknownUserHash;

    public AuthServiceImp(UserRepository userRepository,
                          PasswordEncoder passwordEncoder,
                          JwtTokenService jwtTokenService,
                          Clock clock) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.clock = clock;
        this.unknownUserHash = passwordEncoder.encode("unknown-user");
    }

    @Override
    public AuthResponseDto register(String email, String password) {
        String normalizedEmail = normalizeEmail(email);
        validateEmail(normalizedEmail);
        validatePassword(password);
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw emailAlreadyUsed();
        }

        User user = new User(normalizedEmail, passwordEncoder.encode(password), UserRole.USER, clock.instant());
        try {
            return jwtTokenService.issueToken(userRepository.saveAndFlush(user));
        } catch (DataIntegrityViolationException e) {
            throw emailAlreadyUsed();
        }
    }

    @Override
    public AuthResponseDto login(String email, String password) {
        if (email == null || email.isBlank() || password == null || password.isEmpty()) {
            throw new ApiException("Email and password are required.", HttpStatus.BAD_REQUEST);
        }

        Optional<User> user = userRepository.findByEmail(normalizeEmail(email));
        String hash = user.map(User::getPasswordHash).orElse(unknownUserHash);
        boolean passwordMatches = passwordEncoder.matches(password, hash) && !exceedsBcryptLimit(password);
        return user.filter(found -> passwordMatches && found.isEnabled())
                .map(jwtTokenService::issueToken)
                .orElseThrow(() -> new ApiException("Invalid email or password.", HttpStatus.UNAUTHORIZED));
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private void validateEmail(String email) {
        if (email.length() > MAX_EMAIL_LENGTH || !EMAIL_PATTERN.matcher(email).matches()) {
            throw new ApiException("Email address is not valid.", HttpStatus.BAD_REQUEST);
        }
    }

    private void validatePassword(String password) {
        if (password == null || password.isBlank() || password.length() < MIN_PASSWORD_LENGTH) {
            throw new ApiException("Password must have at least 8 characters.", HttpStatus.BAD_REQUEST);
        }
        if (exceedsBcryptLimit(password)) {
            throw new ApiException("Password must have at most 72 bytes.", HttpStatus.BAD_REQUEST);
        }
    }

    private boolean exceedsBcryptLimit(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES;
    }

    private ApiException emailAlreadyUsed() {
        return new ApiException("An account with this email already exists.", HttpStatus.CONFLICT);
    }
}
