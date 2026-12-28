package com.buybeacon.backend.service;

import java.util.regex.Pattern;

final class ShopIds {

    private static final Pattern VALID =
            Pattern.compile("osm:(node|way|relation):[1-9]\\d{0,18}|place:[A-Za-z0-9_-]{1,506}");

    private ShopIds() {
    }

    static boolean isValid(String shopId) {
        return VALID.matcher(shopId).matches();
    }
}
