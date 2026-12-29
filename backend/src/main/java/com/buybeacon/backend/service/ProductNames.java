package com.buybeacon.backend.service;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

final class ProductNames {

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}");
    private static final Pattern SPACES = Pattern.compile("(?U)[\\s\\p{Cntrl}]+");
    private static final Pattern SEPARATORS = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Set<String> LINK_WORDS =
            Set.of("a", "al", "ale", "cu", "de", "din", "in", "la", "pe", "pentru", "sau", "si");

    static final int MAX_LENGTH = 255;

    private ProductNames() {
    }

    static String normalize(String name) {
        String stripped = DIACRITICS.matcher(Normalizer.normalize(name, Normalizer.Form.NFD)).replaceAll("");
        return stripped.trim().toLowerCase(Locale.ROOT);
    }

    static List<String> words(String text) {
        return Arrays.stream(SEPARATORS.split(Quantity.joinUnits(normalize(text))))
                .filter(word -> word.chars().anyMatch(Character::isLetter) && !LINK_WORDS.contains(word))
                .toList();
    }

    static Optional<String> mainWord(List<String> words) {
        return words.stream()
                .filter(word -> !Character.isDigit(word.charAt(0)))
                .findFirst()
                .or(() -> words.stream().findFirst());
    }

    static boolean isLinkWord(String word) {
        return LINK_WORDS.contains(word);
    }

    static String clean(String name) {
        return SPACES.matcher(name).replaceAll(" ").trim();
    }
}
