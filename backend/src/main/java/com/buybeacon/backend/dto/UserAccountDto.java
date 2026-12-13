package com.buybeacon.backend.dto;

import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.model.UserRole;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

public record UserAccountDto(
        Long id,
        @Schema(example = "ana@example.com")
        String email,
        UserRole role,
        @Schema(description = "Whether the account can log in")
        boolean enabled,
        Instant createdAt) {

    public static UserAccountDto from(User user) {
        return new UserAccountDto(
                user.getId(), user.getEmail(), user.getRole(), user.isEnabled(), user.getCreatedAt());
    }
}
