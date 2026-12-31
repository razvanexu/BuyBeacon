package com.buybeacon.backend.model;

public record CompanyAccountState(long companyId, CompanyRole role, boolean enabled, int tokenVersion) {
}
