package com.buybeacon.backend.dto;

import com.buybeacon.backend.entity.CompanyAccount;
import com.buybeacon.backend.model.CompanyRole;
import io.swagger.v3.oas.annotations.media.Schema;

public record CompanyProfileDto(
        @Schema(description = "Name of the company", example = "Magazinul din colț SRL")
        String name,
        @Schema(description = "Email of the logged-in account", example = "ana@example.com")
        String email,
        @Schema(description = "ADMIN sees everything of the company, MANAGER only the products of their stores")
        CompanyRole role) {

    public static CompanyProfileDto from(CompanyAccount account) {
        return new CompanyProfileDto(account.getCompany().getName(), account.getEmail(), account.getRole());
    }
}
