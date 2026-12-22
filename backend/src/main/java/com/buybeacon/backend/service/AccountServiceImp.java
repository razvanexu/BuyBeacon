package com.buybeacon.backend.service;

import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.UserRole;
import com.buybeacon.backend.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class AccountServiceImp implements AccountService {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
    private static final int MAX_EMAIL_LENGTH = 255;
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_PASSWORD_BYTES = 72;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final String unknownUserHash;

    public AccountServiceImp(UserRepository userRepository, PasswordEncoder passwordEncoder, Clock clock) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.unknownUserHash = passwordEncoder.encode("unknown-user");
    }

    @Override
    public User create(String email, String password, UserRole role) {
        return createWithHash(validateRegistration(email, password), passwordEncoder.encode(password), role);
    }

    @Override
    public String validateRegistration(String email, String password) {
        String normalizedEmail = validateEmailAddress(email);
        validatePassword(password);
        return normalizedEmail;
    }

    @Override
    public String validateEmailAddress(String email) {
        String normalizedEmail = normalizeEmail(email);
        validateEmail(normalizedEmail);
        return normalizedEmail;
    }

    @Override
    public User createWithHash(String normalizedEmail, String passwordHash, UserRole role) {
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw emailAlreadyUsed();
        }

        User user = new User(normalizedEmail, passwordHash, role, clock.instant());
        try {
            return userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw emailAlreadyUsed();
        }
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return userRepository.findByEmail(normalizeEmail(email));
    }

    @Override
    public Optional<User> findByCredentials(String email, String password) {
        Optional<User> user = findByEmail(email);
        String hash = user.map(User::getPasswordHash).orElse(unknownUserHash);
        boolean passwordMatches = matches(password, hash);
        return user.filter(found -> passwordMatches);
    }

    @Override
    public Optional<User> findById(long userId) {
        return userRepository.findById(userId);
    }

    @Override
    public void validateNewPassword(String currentPassword, String newPassword) {
        validatePassword(newPassword);
        if (newPassword.equals(currentPassword)) {
            throw new ApiException(ErrorCode.PASSWORD_UNCHANGED);
        }
    }

    @Override
    @Transactional
    public User changePassword(long userId, String currentPassword, String newPassword) {
        validateNewPassword(currentPassword, newPassword);
        User user = findEnabled(userId);
        if (!matches(currentPassword, user.getPasswordHash())) {
            throw new ApiException(ErrorCode.WRONG_CURRENT_PASSWORD);
        }
        String newHash = passwordEncoder.encode(newPassword);
        if (userRepository.updatePassword(userId, user.getTokenVersion(), newHash) == 0) {
            throw new ApiException(ErrorCode.LOGIN_REQUIRED);
        }
        return findEnabled(userId);
    }

    private User findEnabled(long userId) {
        return userRepository.findById(userId)
                .filter(User::isEnabled)
                .orElseThrow(() -> new ApiException(ErrorCode.LOGIN_REQUIRED));
    }

    private boolean matches(String password, String hash) {
        return password != null && !exceedsBcryptLimit(password) && passwordEncoder.matches(password, hash);
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private void validateEmail(String email) {
        if (email.length() > MAX_EMAIL_LENGTH || !EMAIL_PATTERN.matcher(email).matches()) {
            throw new ApiException(ErrorCode.INVALID_EMAIL);
        }
    }

    @Override
    public void validatePassword(String password) {
        if (password == null || password.isBlank() || password.length() < MIN_PASSWORD_LENGTH) {
            throw new ApiException(ErrorCode.PASSWORD_TOO_SHORT);
        }
        if (exceedsBcryptLimit(password)) {
            throw new ApiException(ErrorCode.PASSWORD_TOO_LONG);
        }
    }

    private boolean exceedsBcryptLimit(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES;
    }

    private ApiException emailAlreadyUsed() {
        return new ApiException(ErrorCode.EMAIL_ALREADY_USED);
    }
}
