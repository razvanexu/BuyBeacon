package com.buybeacon.backend.service;

import com.buybeacon.backend.entity.Store;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ShopIds {

    private static final Pattern VALID =
            Pattern.compile("osm:(node|way|relation):[1-9]\\d{0,18}|place:[A-Za-z0-9_-]{1,506}");
    private static final Pattern COMPANY_STORE =
            Pattern.compile(Store.OWN_ID_PREFIX + "([1-9]\\d{0,17})");

    private ShopIds() {
    }

    static Optional<Long> companyStoreId(String shopId) {
        Matcher matcher = COMPANY_STORE.matcher(shopId);
        return matcher.matches() ? Optional.of(Long.valueOf(matcher.group(1))) : Optional.empty();
    }

    static boolean isValid(String shopId) {
        return VALID.matcher(shopId).matches();
    }
}
