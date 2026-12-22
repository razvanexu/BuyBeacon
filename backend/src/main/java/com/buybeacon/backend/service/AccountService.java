package com.buybeacon.backend.service;

import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.model.UserRole;

import java.util.Optional;

public interface AccountService {

    User create(String email, String password, UserRole role);

    String validateRegistration(String email, String password);

    String validateEmailAddress(String email);

    void validatePassword(String password);

    User createWithHash(String normalizedEmail, String passwordHash, UserRole role);

    Optional<User> findByEmail(String email);

    Optional<User> findByCredentials(String email, String password);

    Optional<User> findById(long userId);

    void validateNewPassword(String currentPassword, String newPassword);

    User changePassword(long userId, String currentPassword, String newPassword);
}
