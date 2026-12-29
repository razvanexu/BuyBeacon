package com.buybeacon.backend.service;

import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

enum WordMatch {
    NONE(0.0),
    SIMILAR(0.6),
    SAME_START(0.7),
    SAME_STEM(0.95),
    SAME_WORD(1.0);

    private static final int MIN_STEM_LENGTH = 3;
    private static final int MAX_ENDING_LENGTH = 3;
    private static final int MIN_SIMILAR_LENGTH = 5;
    private static final Set<String> ENDINGS = Set.of(
            "", "a", "e", "i", "ei", "ele", "elor", "ii", "ile", "ilor", "l", "le", "lor",
            "u", "ua", "ri", "rile", "rilor", "ul", "ului", "uri", "urile", "urilor");

    private static final Set<String> SHORT_STEM_ENDINGS = Set.of(
            "-e", "-uri", "-urile", "-i", "-ul", "-ului", "-le", "a-e", "a-i", "a-ei", "a-ele", "e-i", "e-ele", "uri-urile");
    private static final int SHORT_STEM_LENGTH = 4;
    private static final Set<Set<String>> DIFFERENT_WORDS = Set.of(
            Set.of("mar", "mare"), Set.of("mar", "mari"), Set.of("cola", "coli"), Set.of("cola", "coala"), Set.of("pasta", "paste"),
            Set.of("pasta", "pastile"), Set.of("paste", "pastile"), Set.of("pastei", "pastile"), Set.of("pastei", "pastel"),
            Set.of("carte", "cartele"), Set.of("carti", "cartele"), Set.of("cartea", "cartele"), Set.of("cart", "cartele"),
            Set.of("cana", "canale"), Set.of("casti", "castele"), Set.of("cercei", "cercuri"), Set.of("gard", "garda"),
            Set.of("lama", "lamai"), Set.of("nivea", "nivel"), Set.of("nivea", "nivele"), Set.of("tigai", "tigari"),
            Set.of("tus", "tuse"), Set.of("porumb", "porumbei"), Set.of("vita", "vitale"), Set.of("kit", "kite"),
            Set.of("peste", "pesteri"), Set.of("capra", "capri"), Set.of("capre", "capri"), Set.of("vas", "vasle"),
            Set.of("pasa", "pasari"), Set.of("mine", "mini"), Set.of("lup", "lupe"), Set.of("mari", "marie"));

    private static final Set<Set<String>> IRREGULAR_PLURALS = Set.of(
            Set.of("ou", "oua"), Set.of("ceapa", "cepe"), Set.of("mar", "mere"), Set.of("para", "pere"),
            Set.of("varza", "verze"), Set.of("masa", "mese"), Set.of("geaca", "geci"));
    private static final Set<String> IRREGULAR_WORDS = IRREGULAR_PLURALS.stream()
            .flatMap(Set::stream).collect(Collectors.toUnmodifiableSet());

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
        if (categoryWord.equals(word)) {
            return SAME_WORD;
        }
        Set<String> words = Set.of(word, categoryWord);
        if (DIFFERENT_WORDS.contains(words)) {
            return NONE;
        }
        return IRREGULAR_PLURALS.contains(words)
                ? SAME_STEM
                : compareStems(withoutVowelChange(word), withoutVowelChange(categoryWord));
    }

    static boolean hasOneStart(String word) {
        return word.length() >= MIN_STEM_LENGTH && !IRREGULAR_WORDS.contains(word);
    }

    static Set<String> wordStarts(String word) {
        return Stream.concat(Stream.of(word), IRREGULAR_PLURALS.stream()
                        .filter(forms -> forms.contains(word))
                        .flatMap(Set::stream))
                .map(WordMatch::wordStart)
                .collect(Collectors.toUnmodifiableSet());
    }

    static String wordStart(String word) {
        String stem = withoutVowelChange(word);
        return stem.substring(0, Math.min(MIN_STEM_LENGTH, stem.length()));
    }

    private static WordMatch compareStems(String word, String categoryWord) {
        int common = commonStart(word, categoryWord);
        if (common < MIN_STEM_LENGTH) {
            return NONE;
        }
        if (isInflection(word.substring(0, common), word.substring(common), categoryWord.substring(common))) {
            return SAME_STEM;
        }
        if (common == word.length()) {
            return SAME_START;
        }
        boolean onlyLastLetterDiffers = word.length() >= MIN_SIMILAR_LENGTH && common == word.length() - 1;
        return onlyLastLetterDiffers && categoryWord.length() - word.length() <= MAX_ENDING_LENGTH ? SIMILAR : NONE;
    }

    private static boolean isInflection(String stem, String ending, String otherEnding) {
        if (!ENDINGS.contains(ending) || !ENDINGS.contains(otherEnding)) {
            return false;
        }
        String endings = ending.compareTo(otherEnding) <= 0 ? ending + "-" + otherEnding : otherEnding + "-" + ending;
        if (endings.equals("-l")) {
            return stem.endsWith("u");
        }
        if (stem.length() == MIN_STEM_LENGTH) {
            return endings.equals("-") || SHORT_STEM_ENDINGS.contains(endings);
        }
        return stem.length() > SHORT_STEM_LENGTH || !endings.equals("a-uri");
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
