package com.buybeacon.backend.service;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

record WrittenAddress(String text) {

    record Number(String value, int start, int end) {
    }

    enum StreetMatch {
        SAME,
        ANOTHER,
        UNKNOWN
    }

    private static final String HOUSE_NUMBER = "\\d{1,3}(?:\\s?[-/]?\\s?(?:[a-z]\\b(?!-)|bis\\b))?";
    private static final String NUMBER_OR_RANGE =
            HOUSE_NUMBER + "(?:\\s?[-/]\\s?" + HOUSE_NUMBER + ")*(?!\\w)";
    private static final String DETAIL_NUMBER = "(?:[a-z]{1,2}\\s?)?\\d+(?:\\s?[a-z]\\b)?";
    private static final String DETAIL_VALUE =
            "(?:" + DETAIL_NUMBER + "(?:\\s?[-/+.]\\s?" + DETAIL_NUMBER + ")*|[a-z])(?!\\w)";

    private static final Pattern DETAILS = pattern("\\b(?:bl|bloc(?:ul)?|sc|scara|et|etaj(?:ul)?|ap"
            + "|apartament(?:ul)?|cam|camera|parter|demisol|mezanin|sect|sector(?:ul)?|km|cod(?:\\s+po[sșş]tal)?)"
            + "\\b\\.?(?:\\s*" + DETAIL_VALUE + ")?");
    private static final Pattern ROAD_CODE = pattern("\\b(dn|dj|dc|e)\\s?-?\\s?(\\d{1,4}[a-z]?)(?!\\w)");
    private static final Pattern NUMBER_AFTER_ITS_WORD =
            pattern("\\b(?:nr|num[aă]rul)\\b\\.?\\s*(" + NUMBER_OR_RANGE + ")");
    private static final Pattern NUMBER = pattern("(?<![\\w+/-])(" + NUMBER_OR_RANGE + ")");
    private static final String AREA_KINDS = "jud|jude[tțţ](?:ul)?|com|comuna|sat|satul|mun|municipiul"
            + "|ora[sșş](?:ul)?|loc|localitatea";
    private static final Pattern WORDS_UNKNOWN_TO_THE_MAP =
            pattern("\\b(?:nr|num[aă]rul|" + AREA_KINDS + ")\\b\\.?");
    private static final Pattern TARGU = pattern("\\btg\\b\\.?\\s*");
    private static final Pattern RAMNICU = pattern("\\brm\\b\\.?\\s*");
    private static final Pattern SECTOR = pattern("\\bsect(?:or(?:ul)?)?\\b\\.?\\s*(\\d)\\b");
    private static final Pattern COUNTRY = pattern(",\\s*rom[aâ]nia[\\s.]*(?=(?:,?\\s*\\d{6})?[\\s.,]*$)");
    private static final String AREA_NAME = "\\b\\.?([^,;]*?)(?=[,;]|$|\\b(?:" + AREA_KINDS + ")\\b)";
    private static final Pattern COUNTY_NAME = pattern("\\b(?:jud|jude[tțţ](?:ul)?)" + AREA_NAME);
    private static final Pattern COMMUNE_NAME = pattern("\\b(?:com|comuna)" + AREA_NAME);
    private static final Pattern COMMUNE = pattern("\\b(?:com|comuna)\\b");
    private static final Pattern STREET_KIND = Pattern.compile("\\b(?:(str|strada)|(bd|bld|blvd|bvd|bulevardul?|b-dul)"
            + "|(calea)|(sos|soseaua)|(aleea)|(piata|p-ta)|(spl|splaiul)|(intr|intrarea)|(drumul)|(fundatura)"
            + "|(pasajul)|(prelungirea))\\b");
    private static final Pattern POSTAL_CODE = Pattern.compile("\\b\\d{6}\\b");
    private static final Pattern NAME_WORD = Pattern.compile("[a-z]{3,}");
    private static final Set<String> WORDS_OF_MANY_STREETS = Set.of("din", "cel", "cea", "lui", "sfant", "sfanta",
            "sfantul", "general", "colonel", "maior", "capitan", "locotenent", "doctor", "profesor", "academician",
            "inginer", "regele", "regina");
    private static final int MIN_COMMON_BEGINNING = 5;
    private static final int MAX_DIFFERENT_ENDING = 2;

    String forMapSearch() {
        String kept = DETAILS.matcher(withLongNames(text)).replaceAll(" ");
        kept = ROAD_CODE.matcher(kept).replaceAll("$1$2");
        kept = WORDS_UNKNOWN_TO_THE_MAP.matcher(kept).replaceAll(" ");
        kept = NUMBER.matcher(kept).replaceAll(found -> compact(found.group()));
        return kept.replaceAll("\\s+", " ").replaceAll("(?:\\s*,)+", ",").replaceAll("^[,\\s]+|[,\\s]+$", "");
    }

    List<Number> numbers(String streetOnMap) {
        String kept = hide(ROAD_CODE, hide(DETAILS, text));
        List<Number> afterTheirWord = find(NUMBER_AFTER_ITS_WORD, kept);
        if (!afterTheirWord.isEmpty()) {
            return afterTheirWord;
        }
        List<String> partsOfStreetName = words(streetOnMap);
        return find(NUMBER, kept).stream()
                .filter(number -> !partsOfStreetName.contains(number.value().toLowerCase(Locale.ROOT)))
                .toList();
    }

    boolean hasNumber(String streetOnMap, String numberOnMap) {
        return numbers(streetOnMap).stream().anyMatch(number -> isSameNumber(number.value(), numberOnMap));
    }

    boolean hasOnlyNumber(String streetOnMap, String numberOnMap) {
        List<Number> numbers = numbers(streetOnMap);
        return !numbers.isEmpty()
                && numbers.stream().allMatch(number -> isSameNumber(number.value(), numberOnMap));
    }

    List<String> names(String streetOnMap) {
        String names = withoutNumbers(streetOnMap);
        for (Pattern unneeded : List.of(COUNTY_NAME, COMMUNE_NAME, WORDS_UNKNOWN_TO_THE_MAP)) {
            names = unneeded.matcher(names).replaceAll(" ");
        }
        return wordsWithoutKind(names);
    }

    private String withoutNumbers(String streetOnMap) {
        StringBuilder kept = new StringBuilder(text);
        numbers(streetOnMap).forEach(number ->
                kept.replace(number.start(), number.end(), " ".repeat(number.end() - number.start())));
        String withoutPostalCode = POSTAL_CODE.matcher(kept).replaceAll(" ");
        String names = ROAD_CODE.matcher(withLongNames(withoutPostalCode)).replaceAll("$1$2");
        return DETAILS.matcher(names).replaceAll(" ");
    }

    List<String> county(String streetOnMap) {
        return area(COUNTY_NAME, streetOnMap);
    }

    List<String> commune(String streetOnMap) {
        return area(COMMUNE_NAME, streetOnMap);
    }

    Optional<String> sector() {
        return SECTOR.matcher(text).results().map(sector -> sector.group(1)).findFirst();
    }

    Optional<String> postalCode() {
        return POSTAL_CODE.matcher(text).results().map(MatchResult::group).reduce((first, last) -> last);
    }

    private List<String> area(Pattern pattern, String streetOnMap) {
        Matcher area = pattern.matcher(withoutNumbers(streetOnMap));
        return area.find()
                ? words(WORDS_UNKNOWN_TO_THE_MAP.matcher(area.group(1)).replaceAll(" ")) : List.of();
    }

    boolean canBeOn(String streetOnMap) {
        int kind = streetKind(text);
        return kind == 0 || kind == streetKind(streetOnMap);
    }

    static List<String> wordsWithoutKind(String street) {
        return words(STREET_KIND.matcher(plain(street)).replaceFirst(" "));
    }

    String with(Number number, String newValue) {
        return text.substring(0, number.start()) + newValue + text.substring(number.end());
    }

    boolean mentionsAnyWordOf(String name) {
        List<String> written = words(text);
        return nameWords(name).stream().anyMatch(written::contains);
    }

    boolean namesOnlyTheCommune() {
        return COMMUNE.matcher(text).find();
    }

    private static String withLongNames(String text) {
        String inRomania = COUNTRY.matcher(text).replaceAll(" ");
        return RAMNICU.matcher(TARGU.matcher(inRomania).replaceAll("Târgu ")).replaceAll("Râmnicu ");
    }

    StreetMatch compareStreet(String streetOnMap) {
        List<String> street = nameWords(STREET_KIND.matcher(plain(streetOnMap)).replaceAll(" ")).stream()
                .filter(word -> !WORDS_OF_MANY_STREETS.contains(word))
                .toList();
        int kind = streetKind(text);
        if (street.isEmpty() || kind == 0 || ROAD_CODE.matcher(text).find()) {
            return StreetMatch.UNKNOWN;
        }
        if (street.stream().noneMatch(this::hasWordLike)) {
            return StreetMatch.ANOTHER;
        }
        return hasWordLike(street.getLast()) && kind == streetKind(streetOnMap)
                ? StreetMatch.SAME : StreetMatch.UNKNOWN;
    }

    private boolean hasWordLike(String name) {
        return words(text).stream().anyMatch(word -> word.equals(name) || isSameNameWithAnotherEnding(word, name));
    }

    private static boolean isSameNameWithAnotherEnding(String one, String other) {
        int common = commonBeginning(one, other);
        return common >= MIN_COMMON_BEGINNING
                && common >= Math.min(one.length(), other.length()) - MAX_DIFFERENT_ENDING;
    }

    private static int streetKind(String text) {
        Matcher found = STREET_KIND.matcher(plain(text));
        if (!found.find()) {
            return 0;
        }
        int kind = 1;
        while (found.group(kind) == null) {
            kind++;
        }
        return kind;
    }

    static boolean isSameNumber(String one, String other) {
        List<String> first = numberParts(one);
        List<String> second = numberParts(other);
        return first.stream().anyMatch(second::contains) || isInside(first, second) || isInside(second, first);
    }

    static boolean hasNameWords(String name) {
        return !nameWords(name).isEmpty();
    }

    private static boolean isInside(List<String> number, List<String> range) {
        if (number.size() != 1 || range.size() != 2) {
            return false;
        }
        int value = digits(number.getFirst());
        return digits(range.getFirst()) <= value && value <= digits(range.getLast());
    }

    private static int digits(String number) {
        String digits = number.replaceAll("\\D.*", "");
        return digits.isEmpty() || digits.length() > 4 ? -1 : Integer.parseInt(digits);
    }

    private static List<String> numberParts(String number) {
        return Arrays.stream(compact(number.toLowerCase(Locale.ROOT)).split("[-/;,]"))
                .filter(part -> !part.isEmpty())
                .toList();
    }

    private static String compact(String number) {
        return number.replaceAll("\\s+", "").replaceAll("[-/](?=\\p{Alpha})", "");
    }

    static int commonBeginning(String one, String other) {
        int length = 0;
        while (length < Math.min(one.length(), other.length()) && one.charAt(length) == other.charAt(length)) {
            length++;
        }
        return length;
    }

    private static String hide(Pattern pattern, String text) {
        return pattern.matcher(text).replaceAll(found -> "_".repeat(found.group().length()));
    }

    private static List<Number> find(Pattern pattern, String text) {
        return pattern.matcher(text).results().map(WrittenAddress::toNumber).toList();
    }

    private static Number toNumber(MatchResult found) {
        return new Number(found.group(1), found.start(1), found.end(1));
    }

    private static List<String> nameWords(String name) {
        return words(name).stream().filter(word -> NAME_WORD.matcher(word).matches()).toList();
    }

    static List<String> words(String text) {
        return Arrays.stream(plain(text).split("[^a-z0-9]+")).filter(word -> !word.isEmpty()).toList();
    }

    private static String plain(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    private static Pattern pattern(String regex) {
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);
    }
}
