package com.buybeacon.backend.service;

import java.util.Set;

enum WordMatch {
    NONE(0.0),
    SIMILAR(0.6),
    SAME_START(0.7),
    SAME_STEM(0.95),
    SAME_WORD(1.0);

    private static final int MIN_STEM_LENGTH = 3;
    private static final int MAX_ENDING_LENGTH = 3;
    private static final Set<String> ENDINGS = Set.of(
            "", "a", "e", "i", "ei", "ele", "elor", "ii", "ile", "ilor", "l", "le", "lor",
            "u", "ua", "ri", "rile", "rilor", "ul", "ului", "uri", "urile", "urilor");

    private final double quality;

    WordMatch(double quality) {
        this.quality = quality;
    }

    double quality() {
        return quality;
    }

    boolean isSameProduct() {
        return this == SAME_WORD || this == SAME_STEM;
    }

    static WordMatch between(String word, String categoryWord) {
        return categoryWord.equals(word)
                ? SAME_WORD
                : compareStems(withoutVowelChange(word), withoutVowelChange(categoryWord));
    }

    private static WordMatch compareStems(String word, String categoryWord) {
        int common = commonStart(word, categoryWord);
        if (common < MIN_STEM_LENGTH) {
            return NONE;
        }
        if (ENDINGS.contains(word.substring(common)) && ENDINGS.contains(categoryWord.substring(common))) {
            return SAME_STEM;
        }
        if (common == word.length()) {
            return SAME_START;
        }
        boolean onlyLastLetterDiffers = common == word.length() - 1;
        return onlyLastLetterDiffers && categoryWord.length() - word.length() <= MAX_ENDING_LENGTH ? SIMILAR : NONE;
    }

    private static String withoutVowelChange(String word) {
        return word.replace("oa", "o");
    }

    private static int commonStart(String first, String second) {
        int length = Math.min(first.length(), second.length());
        int common = 0;
        while (common < length && first.charAt(common) == second.charAt(common)) {
            common++;
        }
        return common;
    }
}
