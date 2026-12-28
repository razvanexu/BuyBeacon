package com.buybeacon.backend.service;

import java.util.Optional;

final class TextInput {

    private TextInput() {
    }

    static Optional<String> singleLine(String value, int maxLength) {
        return clean(value, maxLength, "");
    }

    static Optional<String> multiLine(String value, int maxLength) {
        return clean(value, maxLength, "\r\n\t");
    }

    private static Optional<String> clean(String value, int maxLength, String allowedControls) {
        if (value == null) {
            return Optional.empty();
        }
        String clean = value.strip();
        boolean storable = clean.codePoints().allMatch(character -> allowedControls.indexOf(character) >= 0
                || !Character.isISOControl(character) && Character.getType(character) != Character.SURROGATE);
        return clean.isEmpty() || clean.length() > maxLength || !storable ? Optional.empty() : Optional.of(clean);
    }
}
