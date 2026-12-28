package com.buybeacon.backend.dto;

import com.buybeacon.backend.entity.Company;
import com.buybeacon.backend.entity.CompanyAccount;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

public record CompanyDto(
        Long id,
        @Schema(example = "Magazinul din colț SRL")
        String name,
        @Schema(description = "Login email of the company account", example = "firma@example.com")
        String email,
        boolean enabled,
        Instant createdAt) {

    public static CompanyDto from(CompanyAccount account) {
        Company company = account.getCompany();
        return new CompanyDto(company.getId(), company.getName(), account.getEmail(),
                company.isEnabled(), company.getCreatedAt());
    }
}
