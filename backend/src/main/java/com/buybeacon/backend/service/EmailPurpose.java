package com.buybeacon.backend.service;

enum EmailPurpose {
    ACCOUNT_CODE("account-email-rate:"),
    COMPANY_LINK("company-link-rate:");

    private final String prefix;

    EmailPurpose(String prefix) {
        this.prefix = prefix;
    }

    String keyOf(String email) {
        return prefix + email;
    }
}
