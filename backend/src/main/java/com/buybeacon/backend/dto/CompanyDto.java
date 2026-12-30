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
        @Schema(description = "Days after which its stock is shown as old, null for the general limit", example = "30")
        Integer stockDays,
        Instant createdAt) {

    public static CompanyDto from(CompanyAccount account) {
        Company company = account.getCompany();
        return new CompanyDto(company.getId(), company.getName(), account.getEmail(),
                company.isEnabled(), company.getStockDays(), company.getCreatedAt());
    }
}
