package com.buybeacon.backend.dto;

import com.buybeacon.backend.entity.CompanyAccount;
import io.swagger.v3.oas.annotations.media.Schema;

public record CompanyManagerDto(
        Long id,
        @Schema(example = "Ana Pop")
        String name,
        @Schema(example = "ana@example.com")
        String email,
        @Schema(description = "Null if it was not given", example = "0722 000 000")
        String phone,
        boolean enabled,
        @Schema(description = "False until the manager opens the link from the email and chooses a password")
        boolean passwordSet) {

    public static CompanyManagerDto from(CompanyAccount manager) {
        return new CompanyManagerDto(manager.getId(), manager.getName(), manager.getEmail(), manager.getPhone(),
                manager.isEnabled(), manager.hasPassword());
    }
}
