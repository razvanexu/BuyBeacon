package com.buybeacon.backend.service;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

final class ProductNames {

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}");
    private static final Pattern SPACES = Pattern.compile("(?U)[\\s\\p{Cntrl}]+");

    private ProductNames() {
    }

    static String normalize(String name) {
        String stripped = DIACRITICS.matcher(Normalizer.normalize(name, Normalizer.Form.NFD)).replaceAll("");
        return stripped.trim().toLowerCase(Locale.ROOT);
    }

    static String clean(String name) {
        return SPACES.matcher(name).replaceAll(" ").trim();
    }
}
