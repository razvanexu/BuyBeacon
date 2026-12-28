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

import java.time.Clock;
import java.util.Optional;

@Service
public class AccountServiceImp implements AccountService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final CredentialRules credentialRules;

    public AccountServiceImp(UserRepository userRepository, PasswordEncoder passwordEncoder, Clock clock,
                             CredentialRules credentialRules) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.credentialRules = credentialRules;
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
        return credentialRules.validateEmail(email);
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
        return credentialRules.normalizeEmail(email).flatMap(userRepository::findByEmail);
    }

    @Override
    public Optional<User> findByCredentials(String email, String password) {
        Optional<User> user = findByEmail(email);
        String hash = user.map(User::getPasswordHash).orElse(credentialRules.unknownAccountHash());
        boolean passwordMatches = credentialRules.matches(password, hash);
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
        if (!credentialRules.matches(currentPassword, user.getPasswordHash())) {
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

    @Override
    public void validatePassword(String password) {
        credentialRules.validatePassword(password);
    }

    private ApiException emailAlreadyUsed() {
        return new ApiException(ErrorCode.EMAIL_ALREADY_USED);
    }
}
