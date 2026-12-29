package com.buybeacon.backend.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

final class Quantity {

    private static final String LENGTH = "mm";
    private static final Set<String> DIVISIBLE = Set.of("ml", "mg", LENGTH);
    private static final Unit NO_UNIT = new Unit("", 1, false);
    private static final Map<String, Unit> UNITS = units(
            new Unit("ml", 1, false, "ml", "mililitru", "mililitri"),
            new Unit("ml", 10, false, "cl", "centilitru", "centilitri"),
            new Unit("ml", 1_000, true, "l", "litru", "litri"),
            new Unit("mg", 1, false, "mg", "miligram", "miligrame"),
            new Unit("mg", 1_000, false, "g", "gr", "gram", "grame"),
            new Unit("mg", 1_000_000, true, "kg", "kilogram", "kilograme"),
            new Unit(LENGTH, 1, false, "mm", "milimetru", "milimetri"),
            new Unit(LENGTH, 10, false, "cm", "centimetru", "centimetri"),
            new Unit(LENGTH, 1_000, true, "m", "metru", "metri"),
            new Unit("mmp", 1, true, "mmp", "mm2", "mm²"),
            new Unit("mp", 1, true, "mp", "m2", "m²"),
            new Unit("w", 1, false, "w", "wat", "wati", "watt"),
            new Unit("w", 1_000, true, "kw"),
            new Unit("wh", 1, false, "wh"),
            new Unit("wh", 1_000, true, "kwh"),
            new Unit("v", 1, false, "v", "volt", "volti"),
            new Unit("mah", 1, false, "mah"),
            new Unit("mah", 1_000, true, "ah"),
            new Unit("hz", 1, false, "hz"),
            new Unit("hz", 1_000, true, "khz"),
            new Unit("hz", 1_000_000, true, "mhz"),
            new Unit("hz", 1_000_000_000, true, "ghz"),
            new Unit("lm", 1, false, "lm", "lumen", "lumeni"),
            new Unit("k", 1, false, "k"),
            new Unit("gb", 1, false, "gb"),
            new Unit("gb", 1_000, true, "tb"),
            new Unit("c", 1, false, "c", "°c", "° c"),
            new Unit("", 1, false, "buc", "bucata", "bucati", "inch", "inci", "toli", "\"", "”"));

    static final String NUMBER =
            "(?:\\d++(?:[.,]\\d++)*+|(?:(?<![\\p{L}\\p{N}.,])|(?<=\\d[x×*]))[.,]\\d++)";
    static final String FRACTION = "(?:\\d++\\s)?\\d++/[1-9]\\d*+(?!/\\d)";
    private static final Pattern REAL_FRACTION = Pattern.compile("(?:\\d+\\s)?(?:1/2|[12]/3|[13]/4|[1357]/8|\\d{1,2}/16)");
    private static final Pattern SIZE_WITH_SLASH = Pattern.compile("\\d{2,}/\\d{3,}|\\d{3,}/\\d{2,}");
    private static final String PLAIN = "=";
    static final String BEFORE_TIMES = "(?=[x×*][.,]?\\d)";
    static final String END = "(?![\\p{L}\\p{N}])";
    static final String TIMES = "\\s?[x×*]\\s?";
    static final String UNIT = anyOf(UNITS.keySet().stream());
    private static final String LENGTH_UNIT = anyOf(UNITS.entrySet().stream()
            .filter(unit -> unit.getValue().symbol().equals(LENGTH))
            .map(Map.Entry::getKey));
    private static final String SIDE_END = "(?:" + END + "|" + BEFORE_TIMES + ")";
    private static final String SIDE = NUMBER + "(?:\\s?" + LENGTH_UNIT + SIDE_END + ")?";
    static final String DIMENSIONS = SIDE + "(?:" + TIMES + SIDE + "){1,2}" + END
            + "(?!\\s?%)(?!\\s?(?:de\\s)?" + UNIT + END + ")(?!" + TIMES + "\\d)";

    private static final Pattern DIMENSIONS_ONLY = Pattern.compile("(?<![\\p{L}\\p{N}.,])" + DIMENSIONS);
    private static final Pattern SIDE_PARTS =
            Pattern.compile("(?<number>" + NUMBER + ")(?:\\s?(?<unit>" + LENGTH_UNIT + ")" + SIDE_END + ")?");
    private static final String PACKED_UNIT = "\\s?(?:de\\s)?" + anyOf(UNITS.entrySet().stream()
            .filter(unit -> !unit.getValue().symbol().equals(LENGTH) && !unit.getValue().symbol().isEmpty())
            .map(Map.Entry::getKey));
    private static final Pattern COUNTED = Pattern.compile("(?<![\\p{L}\\p{N}.,])(?:"
            + "(?<count>" + NUMBER + ")" + TIMES + "(?<size>" + NUMBER + ")" + PACKED_UNIT + END
            + "|(?<firstSize>" + NUMBER + ")" + PACKED_UNIT + TIMES + "(?<lastCount>" + NUMBER + ")" + END + ")");
    private static final Pattern THOUSANDS = Pattern.compile("[1-9]\\d{0,2}(?:[.,]\\d{3})+");
    private static final Pattern SPACED_THOUSANDS = Pattern.compile(
            "(?<![\\p{L}\\p{N}.,])[1-9]\\d{0,2}(?: 000)+(?=\\s?(?:de\\s)?" + UNIT + END + ")");
    private static final Pattern SPACED_UNIT = Pattern.compile(
            "(?<![\\p{L}\\p{N}.,])(" + NUMBER + ")\\s(?:de\\s)?(" + UNIT + "|x)" + END);
    private static final Pattern DECIMAL = Pattern.compile("\\d+|\\d*[.,]\\d+");

    private Quantity() {
    }

    static String joinThousands(String text) {
        return SPACED_THOUSANDS.matcher(text).replaceAll(number -> number.group().replace(" ", ""));
    }

    static String joinUnits(String text) {
        return SPACED_UNIT.matcher(text).replaceAll("$1$2");
    }

    static String bare(String number) {
        return number.chars().allMatch(Character::isDigit) ? number : normalize(number, false, 1);
    }

    static String percent(String number) {
        return normalize(number, true, 1) + "%";
    }

    static String range(String number, String upperNumber, String unitName, boolean isPercent) {
        if (isPercent) {
            return normalize(number, true, 1) + "-" + percent(upperNumber);
        }
        Unit unit = unitName == null ? NO_UNIT : UNITS.get(unitName);
        return unit.normalize(number) + "-" + unit.normalize(upperNumber) + unit.symbol();
    }

    static List<String> fraction(String fraction, String unitName, boolean isPercent) {
        if (unitName == null && !isPercent) {
            return List.of(SIZE_WITH_SLASH.matcher(fraction).matches() ? dimensions(fraction.replace('/', 'x')) : fraction);
        }
        if (!isPercent && UNITS.get(unitName).symbol().isEmpty()) {
            return List.of(fraction);
        }
        String[] parts = fraction.split("[\\s/]");
        if (isPercent || !DIVISIBLE.contains(UNITS.get(unitName).symbol())
                || !REAL_FRACTION.matcher(fraction).matches()) {
            return IntStream.range(0, parts.length)
                    .mapToObj(i -> i < parts.length - 2 ? bare(parts[i])
                            : isPercent ? percent(parts[i]) : of(parts[i], unitName))
                    .toList();
        }
        BigDecimal value = new BigDecimal(parts[parts.length - 2])
                .divide(new BigDecimal(parts[parts.length - 1]), MathContext.DECIMAL64);
        String number = (parts.length == 3 ? value.add(new BigDecimal(parts[0])) : value).toPlainString();
        return List.of(scale(number, UNITS.get(unitName).factor()) + UNITS.get(unitName).symbol());
    }

    static String of(String number, String unitName) {
        Unit unit = UNITS.get(unitName);
        return unit.symbol().isEmpty() ? bare(number) : unit.normalize(number) + unit.symbol();
    }

    static String dimensions(String text) {
        return join(sides(text));
    }

    static List<String> dimensionParts(String text) {
        return DIMENSIONS_ONLY.matcher(text).results().map(MatchResult::group).flatMap(dimensions -> {
            List<Side> sides = sides(dimensions);
            Stream<String> pairs = sides.size() < 3 ? Stream.empty() : IntStream.range(0, sides.size())
                    .mapToObj(skipped -> join(IntStream.range(0, sides.size())
                            .filter(i -> i != skipped).mapToObj(sides::get).toList()));
            return Stream.concat(sides.stream().map(Side::text), pairs);
        }).toList();
    }

    private static List<Side> sides(String text) {
        List<String> numbers = new ArrayList<>();
        List<String> unitNames = new ArrayList<>();
        Matcher side = SIDE_PARTS.matcher(text);
        while (side.find()) {
            numbers.add(side.group("number"));
            unitNames.add(side.group("unit"));
        }
        String lastUnit = unitNames.getLast();
        return IntStream.range(0, numbers.size())
                .mapToObj(i -> new Side(numbers.get(i), unitNames.get(i) == null ? lastUnit : unitNames.get(i)))
                .toList();
    }

    private static String join(List<Side> sides) {
        String plain = sides.stream().map(side -> bare(side.number())).sorted().collect(Collectors.joining("x"));
        List<String> units = sides.stream().map(Side::unitName).filter(Objects::nonNull).distinct().toList();
        if (units.isEmpty()) {
            return plain;
        }
        String text = sides.stream().map(Side::text).sorted().collect(Collectors.joining("x"));
        return units.size() == 1 ? text + PLAIN + plain : text;
    }

    static List<String> countedSizes(String text) {
        return COUNTED.matcher(text).results()
                .map(pack -> Stream.of("count", "size", "firstSize", "lastCount").map(pack::group)
                        .filter(Objects::nonNull).map(Quantity::bare).sorted().collect(Collectors.joining("x")))
                .toList();
    }

    static boolean areSame(String quantity, String other) {
        return withoutPlain(quantity).equals(withoutPlain(other))
                || quantity.endsWith(PLAIN + other) || other.endsWith(PLAIN + quantity);
    }

    static boolean canBeNegative(String unitName) {
        return unitName == null || Set.of("v", "c").contains(UNITS.get(unitName).symbol());
    }

    private static String withoutPlain(String quantity) {
        return quantity.split(PLAIN)[0];
    }

    private static String normalize(String number, boolean usesDecimals, long factor) {
        String value = number;
        if (THOUSANDS.matcher(number).matches() && !usesDecimals) {
            value = number.replaceAll("[.,]", "");
        } else if (!DECIMAL.matcher(number).matches()) {
            return number.replace(',', '.');
        }
        return scale(value.replace(',', '.'), factor);
    }

    private static String scale(String number, long factor) {
        return new BigDecimal(number).multiply(BigDecimal.valueOf(factor)).stripTrailingZeros().toPlainString();
    }

    private static String anyOf(Stream<String> words) {
        return words.sorted(Comparator.comparing(String::length).reversed().thenComparing(Comparator.naturalOrder()))
                .collect(Collectors.joining("|", "(?:", ")"));
    }

    private static Map<String, Unit> units(Unit... units) {
        return Stream.of(units)
                .flatMap(unit -> unit.names().stream().map(name -> Map.entry(name, unit)))
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    private record Side(String number, String unitName) {

        String text() {
            return unitName == null ? bare(number) : of(number, unitName);
        }
    }

    private record Unit(String symbol, long factor, boolean usesDecimals, List<String> names) {

        Unit(String symbol, long factor, boolean usesDecimals, String... names) {
            this(symbol, factor, usesDecimals, List.of(names));
        }

        String normalize(String number) {
            return Quantity.normalize(number, usesDecimals, factor);
        }
    }
}
