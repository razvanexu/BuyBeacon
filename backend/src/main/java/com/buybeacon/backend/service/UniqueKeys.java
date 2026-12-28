package com.buybeacon.backend.service;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Locale;

final class UniqueKeys {

    static final String COMPANY_EMAIL = "company_accounts_email_key";
    static final String COMPANY_SHOP = "stores_company_shop_key";
    static final String APPROVED_SHOP = "stores_approved_shop_key";

    private UniqueKeys() {
    }

    static boolean isViolated(DataIntegrityViolationException exception, String key) {
        return exception.getCause() instanceof ConstraintViolationException violation
                && violation.getConstraintName() != null
                && violation.getConstraintName().toLowerCase(Locale.ROOT).contains(key);
    }
}
