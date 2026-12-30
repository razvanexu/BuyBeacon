package com.buybeacon.backend.service;

import com.buybeacon.backend.service.ProductTerm.Presence;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

final class ProductTermParser {

    private static final String COMMA = ",";
    private static final String AND = "&";
    private static final String PLUS = "+";
    private static final String CLOSING = ")";
    private static final String ATTACHED_PLUS = "(?:\\+(?![\\p{L}\\p{N}]))?";
    private static final Pattern TOKEN = Pattern.compile(
            "(?<viscosity>(?<![\\p{L}\\p{N}])\\d{1,2}w-?\\d{2}" + Quantity.END + ")"
                    + "|(?<dimensions>" + Quantity.DIMENSIONS + ")"
                    + "|(?<minus>(?<![\\p{L}\\p{N}])[-‐‑−–])?"
                    + "(?:(?<fraction>" + Quantity.FRACTION + ")"
                    + "|(?<number>" + Quantity.NUMBER + ")(?:[-–](?<upper>" + Quantity.NUMBER + "))?)"
                    + "(?:\\s?(?<percent>%)"
                    + "|\\s?(?:de\\s)?(?<unit>" + Quantity.UNIT + ")(?:" + Quantity.END + "|" + Quantity.BEFORE_TIMES + ")"
                    + "|(?<attached>\\+)(?![\\p{L}\\p{N}])"
                    + "|" + Quantity.END
                    + "|" + Quantity.BEFORE_TIMES + ")"
                    + "|(?<times>(?<=\\d|\\d[\\p{L}%°\"]{1,2})" + Quantity.TIMES + "(?=[.,]?\\d))"
                    + "|(?<code>" + Quantity.NUMBER + "[\\p{L}\\p{N}]+" + ATTACHED_PLUS + ")"
                    + "|(?<word>[\\p{L}\\p{N}]+" + ATTACHED_PLUS + ")"
                    + "|(?<comma>,)|(?<and>[&/])|(?<plus>\\+(?!\\d))|(?<closing>\\))");

    private static final Pattern EDGES = Pattern.compile("^[^\\p{L}\\p{N}]+|[^\\p{L}\\p{N}]+$");
    private static final Set<String> EXCLUDING_WORDS = Set.of("fara", "non", "nu");
    private static final Set<String> UNCERTAIN_WORDS = Set.of(
            "eventual", "poate", "posibil", "posibile", "pot", "prelucreaza", "proceseaza", "putea", "urme");
    private static final String FACTORY = "unitate";
    private static final Set<String> CONTAIN_WORDS = Set.of("contine", "contin");
    private static final Set<String> AND_WORDS = Set.of("si", "sau", "and", AND);
    private static final Set<String> ENDING_WORDS = Set.of("cu", "din", "in", "la", "pe", "pentru", PLUS, CLOSING);
    private static final Set<String> NOUNS_LIKE_LINKS = Set.of("a", "al", "in", "pe");
    private static final String FLAX = "in";
    private static final String COPPER = "cu";
    private static final String VITAMIN = "vitamin";
    private static final Pattern LENGTHS = Pattern.compile("\\d.*(?:x|mm).*");
    private static final Set<String> FILLERS = Set.of("de", "max", "maxim", CLOSING);
    private static final Set<String> CONTENT_WORDS = Set.of("adaos", "continut", "urme");
    private static final Set<String> ZERO_WORDS = Set.of("0", "0%", "0ml", "0mg", "zero");
    private static final Set<String> ALCOHOL_FREE_LABELS = Set.of("0", "0%", "zero");
    private static final Pattern COUNT = Pattern.compile("x\\d{1,2}|\\d{1,2}x");
    private static final int MAX_CODE_LETTERS = 3;
    private static final Pattern CODE_START = Pattern.compile(
            "(?<![\\p{L}\\p{N}])(?:\\p{L}{1," + MAX_CODE_LETTERS + "}-|[\\p{L}&&[^x]] )$");
    private static final Pattern NEEDLE_START = Pattern.compile("(?<![\\p{L}\\p{N}])ace? $");
    private static final String GAUGE = "g";
    private static final Pattern NUMBER_AND_FRACTION = Pattern.compile("\\d{2,}\\s.+");
    private static final Pattern ATTACHED_TIMES = Pattern.compile("(?<![\\p{L}\\p{N}])[x×*](?=\\d)");
    private static final Pattern SMALL_COUNT = Pattern.compile("\\d{1,3}\\+?");
    private static final Pattern PLAIN_BEFORE = Pattern.compile("(?:^|[\\p{L}\\p{N}(),.;:×*-]) ?$");
    private static final Pattern PLAIN_AFTER = Pattern.compile("^ ?(?:$|[\\p{L}\\p{N}(),.;:×*-])");
    private static final Pattern LEFT_TIMES = Pattern.compile("(?<![\\p{L}\\p{N}])[x×*](?![\\p{L}\\p{N}])");
    private static final Pattern LEFT_LINKS = Pattern.compile("^(?:(?:de|cu) )+|(?: (?:de|cu))+$");
    private static final String VOLUME = "vol";
    private static final String ALCOHOL = "alcool";
    private static final Set<String> ALCOHOLIC_DRINKS = Set.of("bere", "beri", "cidru", "vin", "sampanie", "lichior");
    private static final Set<String> TIMES_WORDS = Set.of("x", "×");
    private static final Set<String> ADDED_WORDS = Set.of("adaugat", "adaugata", "adaugate", "adaugati");
    private static final String FREE = "free";
    private static final Set<String> SUBSTANCES = Set.of(
            "alcool", "calorii", "cofeina", "gluten", "grasime", "grasimi", "lactoza", "sare", "zahar");
    private static final Set<String> ALLERGENS = Set.of(
            "alune", "arahide", "grau", "lapte", "migdale", "mustar", "nuci", "ou", "oua", "peste", "soia", "susan",
            "telina");
    private static final Map<String, String> ENGLISH_SUBSTANCES = Map.of(
            "alcohol", "alcool", "caffeine", "cofeina", "fat", "grasime", "lactose", "lactoza", "sugar", "zahar");

    private final List<String> tokens;
    private final Presence[] presences;
    private boolean isUnlabeledAlcoholFree;

    private ProductTermParser(List<String> tokens) {
        this.tokens = new ArrayList<>(tokens);
        this.presences = new Presence[tokens.size()];
    }

    static List<ProductTerm> parse(String name) {
        String text = Quantity.joinThousands(ProductNames.normalize(ProductNames.clean(name)));
        List<String> tokens = TOKEN.matcher(text).results()
                .filter(match -> match.group("times") == null)
                .flatMap(match -> tokens(match).stream())
                .filter(token -> !token.equals(VOLUME))
                .toList();
        ProductTermParser parser = new ProductTermParser(tokens);
        parser.readExclusions();
        parser.skipTimesWords();
        parser.readZeroAmounts();
        parser.readAlcoholFreeDrinks();
        parser.readFreeLabels();
        parser.readUncertainContents();
        Stream<ProductTerm> implied = Stream.of(Quantity.countedSizes(text), Quantity.dimensionParts(text))
                .flatMap(List::stream)
                .map(size -> new ProductTerm(size, Presence.IMPLIED));
        return Stream.of(parser.terms(), parser.impliedTerms(), implied).flatMap(terms -> terms).distinct().toList();
    }

    static List<String> namesWithoutQuantities(String name) {
        String text = Quantity.joinThousands(ProductNames.normalize(ProductNames.clean(name)));
        return Stream.of(withoutSizes(text), withoutCount(ATTACHED_TIMES.matcher(text).replaceAll("$0 ")))
                .flatMap(words -> Stream.of(ProductNames.clean(words), withoutPunctuation(words)))
                .map(words -> LEFT_LINKS.matcher(words).replaceAll(""))
                .filter(words -> words.chars().anyMatch(Character::isLetterOrDigit))
                .distinct()
                .toList();
    }

    private static String withoutSizes(String text) {
        return ProductNames.clean(TOKEN.matcher(text).replaceAll(
                match -> isPackageSize(text, match) ? " " : Matcher.quoteReplacement(match.group())));
    }

    private static String withoutCount(String name) {
        String text = withoutSizes(name);
        List<MatchResult> numbers = TOKEN.matcher(text).results().filter(match -> isNumber(text, match)).toList();
        if (numbers.isEmpty()) {
            return text.equals(name) ? text : LEFT_TIMES.matcher(text).replaceAll(" ");
        }
        MatchResult number = numbers.getFirst();
        if (numbers.size() > 1 || !isCount(text, number)) {
            return text;
        }
        return LEFT_TIMES.matcher(text.substring(0, number.start()) + " " + text.substring(number.end())).replaceAll(" ");
    }

    private static String withoutPunctuation(String words) {
        return Stream.of(words.split(" "))
                .map(word -> EDGES.matcher(word).replaceAll(""))
                .filter(word -> !word.isEmpty())
                .collect(Collectors.joining(" "));
    }

    private static boolean isPackageSize(String text, MatchResult match) {
        String unit = match.group("unit");
        if (unit == null) {
            return match.group("times") != null || match.group("percent") != null;
        }
        if (unit.equals(GAUGE) && NEEDLE_START.matcher(text.substring(0, match.start())).find()) {
            return false;
        }
        String fraction = match.group("fraction");
        return fraction == null
                ? Quantity.isContent(unit) || Quantity.isPieces(unit)
                : Quantity.isContent(unit) && !NUMBER_AND_FRACTION.matcher(fraction).matches();
    }

    private static boolean isNumber(String text, MatchResult match) {
        return match.group("number") != null && match.group("unit") == null && match.group("percent") == null
                && !isCode(text, match);
    }

    private static boolean isCount(String text, MatchResult number) {
        return SMALL_COUNT.matcher(number.group()).matches()
                && PLAIN_BEFORE.matcher(text.substring(0, number.start())).find()
                && PLAIN_AFTER.matcher(text.substring(number.end())).find();
    }

    private static boolean isCode(String text, MatchResult match) {
        return CODE_START.matcher(text.substring(0, match.start())).find();
    }

    private static List<String> tokens(MatchResult match) {
        if (match.group("viscosity") != null) {
            return List.of(match.group("viscosity").replace("-", ""));
        }
        if (match.group("dimensions") != null) {
            return List.of(Quantity.dimensions(match.group("dimensions")));
        }
        String unit = match.group("unit");
        boolean isPercent = match.group("percent") != null;
        String number = match.group("number");
        List<String> quantities = null;
        if (match.group("fraction") != null) {
            quantities = Quantity.fraction(match.group("fraction"), unit, isPercent);
        } else if (number != null && match.group("upper") != null) {
            quantities = List.of(Quantity.range(number, match.group("upper"), unit, isPercent));
        } else if (number != null) {
            String quantity = isPercent ? Quantity.percent(number)
                    : unit == null ? Quantity.bare(number) : Quantity.of(number, unit);
            quantities = List.of(match.group("attached") == null ? quantity : quantity + PLUS);
        }
        if (quantities != null) {
            boolean isNegative = match.group("minus") != null && !isPercent && Quantity.canBeNegative(unit)
                    && !ZERO_WORDS.contains(quantities.getFirst());
            return isNegative
                    ? Stream.concat(Stream.of("-" + quantities.getFirst()), quantities.stream().skip(1)).toList()
                    : quantities;
        }
        if (match.group("code") != null) {
            return List.of(match.group("code").replace(',', '.'));
        }
        return List.of(match.group("and") != null ? AND : match.group());
    }

    private void readExclusions() {
        boolean[] listAhead = listAhead();
        boolean excludeNext = false;
        boolean afterExclusion = false;
        boolean inList = false;
        for (int i = 0; i < tokens.size(); i++) {
            String token = tokens.get(i);
            boolean lastIsAbsent = i > 0 && presences[i - 1] == Presence.ABSENT;
            if (EXCLUDING_WORDS.contains(token)) {
                excludeNext = true;
                afterExclusion = true;
                inList = false;
            } else if (CONTAIN_WORDS.contains(token)) {
                excludeNext = i > 0 && tokens.get(i - 1).equals("nu");
                afterExclusion = excludeNext;
                inList = false;
                presences[i] = excludeNext ? null : Presence.PRESENT;
            } else if (lastIsAbsent && ADDED_WORDS.contains(token)) {
                presences[i] = Presence.IMPLIED;
            } else if (token.equals(COMMA)) {
                excludeNext = false;
                inList = afterExclusion && listAhead[i + 1];
            } else if (AND_WORDS.contains(token)) {
                excludeNext = lastIsAbsent;
            } else if (token.equals("de")) {
                excludeNext = lastIsAbsent && CONTENT_WORDS.contains(tokens.get(i - 1));
            } else if (isEnding(i)) {
                excludeNext = false;
                afterExclusion = lastIsAbsent && token.equals("din");
                inList = false;
            } else if (!ProductNames.isLinkWord(token) || isNoun(i)) {
                boolean mayBeExcluded = inList || afterExclusion && isIngredient(token) && !hasPercentage(i);
                presences[i] = excludeNext ? Presence.ABSENT : mayBeExcluded ? Presence.UNCLEAR : Presence.PRESENT;
                excludeNext = false;
                if (isQuantity(token)) {
                    presences[i] = Presence.PRESENT;
                    afterExclusion = afterExclusion && isListContinued(i);
                    inList = false;
                }
            }
        }
    }

    private void skipTimesWords() {
        for (int i = 1; i < tokens.size() - 1; i++) {
            if (TIMES_WORDS.contains(tokens.get(i)) && isQuantity(tokens.get(i - 1)) && isQuantity(tokens.get(i + 1))) {
                presences[i] = null;
            }
        }
        int last = tokens.size() - 1;
        if (last > 1 && isLoneTimesWord(last - 1) && isCount(last)) {
            presences[last - 1] = Presence.IMPLIED;
        }
        if (last > 1 && isLoneTimesWord(1) && isCount(0)) {
            presences[1] = Presence.IMPLIED;
        }
    }

    private boolean isLoneTimesWord(int i) {
        return TIMES_WORDS.contains(tokens.get(i)) && presences[i] == Presence.PRESENT;
    }

    private boolean isCount(int i) {
        return tokens.get(i).chars().allMatch(Character::isDigit);
    }

    private void readZeroAmounts() {
        for (int i = 0; i < tokens.size(); i++) {
            if (!ZERO_WORDS.contains(tokens.get(i))) {
                continue;
            }
            int previous = skipFillers(i - 1, -1);
            int next = skipFillers(i + 1, 1);
            boolean after = next < tokens.size()
                    && (isIngredient(tokens.get(next)) || CONTENT_WORDS.contains(tokens.get(next)));
            boolean before = previous > 0 && presences[previous] != Presence.ABSENT
                    && (SUBSTANCES.contains(tokens.get(previous))
                    || !after && ALLERGENS.contains(tokens.get(previous)));
            after = after && !(before && hasOwnAmount(next));
            if (before) {
                presences[previous] = after || ALLERGENS.contains(tokens.get(previous))
                        ? Presence.UNCLEAR
                        : Presence.ABSENT;
            }
            if (after) {
                presences[next] = before ? Presence.UNCLEAR : Presence.ABSENT;
                int content = skipFillers(next + 1, 1);
                if (CONTENT_WORDS.contains(tokens.get(next)) && content < tokens.size() && presences[content] != null) {
                    presences[content] = presences[next];
                }
            }
            if (after && !before || previous > 0 && presences[previous] == Presence.ABSENT) {
                presences[i] = Presence.IMPLIED;
            }
        }
    }

    private void readAlcoholFreeDrinks() {
        if (tokens.isEmpty() || !ALCOHOLIC_DRINKS.contains(tokens.getFirst()) || tokens.contains(ALCOHOL)) {
            return;
        }
        for (int i = 1; i < tokens.size(); i++) {
            if (ALCOHOL_FREE_LABELS.contains(tokens.get(i)) && presences[i] == Presence.PRESENT) {
                presences[i] = Presence.IMPLIED;
                isUnlabeledAlcoholFree = true;
            }
        }
    }

    private boolean hasPercentage(int ingredient) {
        return ingredient + 1 < tokens.size() && tokens.get(ingredient + 1).endsWith("%")
                && !ZERO_WORDS.contains(tokens.get(ingredient + 1));
    }

    private boolean hasOwnAmount(int ingredient) {
        int amount = skipFillers(ingredient + 1, 1);
        return amount < tokens.size() && (isQuantity(tokens.get(amount)) || ZERO_WORDS.contains(tokens.get(amount)));
    }

    private int skipFillers(int start, int step) {
        int i = start;
        while (i >= 0 && i < tokens.size() && FILLERS.contains(tokens.get(i))) {
            i += step;
        }
        return i;
    }

    private void readFreeLabels() {
        for (int i = 1; i < tokens.size(); i++) {
            if (!tokens.get(i).equals(FREE) || !markFree(i - 1, Presence.ABSENT)) {
                continue;
            }
            presences[i] = null;
            int separator = i - 2;
            while (separator > 1 && (AND_WORDS.contains(tokens.get(separator)) || tokens.get(separator).equals(COMMA))
                    && markFree(separator - 1, tokens.get(separator).equals(COMMA) ? Presence.UNCLEAR : Presence.ABSENT)) {
                separator -= 2;
            }
        }
    }

    private boolean markFree(int index, Presence presence) {
        String ingredient = ENGLISH_SUBSTANCES.getOrDefault(tokens.get(index), tokens.get(index));
        if (!isIngredient(ingredient)) {
            return false;
        }
        tokens.set(index, ingredient);
        presences[index] = presence;
        return true;
    }

    private void readUncertainContents() {
        boolean uncertain = false;
        for (int i = 1; i < tokens.size(); i++) {
            String token = tokens.get(i);
            if (isQuantity(token)) {
                uncertain = uncertain && isListContinued(i);
                continue;
            }
            if (isEnding(i)) {
                uncertain = false;
            } else if ((UNCERTAIN_WORDS.contains(token) || isFactory(i)) && presences[i] != Presence.ABSENT) {
                uncertain = true;
            }
            if (uncertain && presences[i] == Presence.PRESENT) {
                presences[i] = Presence.UNCLEAR;
            }
        }
    }

    private boolean isListContinued(int quantity) {
        return quantity + 1 < tokens.size()
                && (tokens.get(quantity + 1).equals(COMMA) || AND_WORDS.contains(tokens.get(quantity + 1)));
    }

    private boolean[] listAhead() {
        boolean[] listAhead = new boolean[tokens.size() + 1];
        for (int i = tokens.size() - 1; i >= 0; i--) {
            String token = tokens.get(i);
            listAhead[i] = AND_WORDS.contains(token)
                    || !isEnding(i) && !isQuantity(token) && listAhead[i + 1];
        }
        return listAhead;
    }

    private boolean isFactory(int i) {
        if (i < 2 || !tokens.get(i).equals(FACTORY)) {
            return false;
        }
        String previous = tokens.get(i - 1);
        return previous.equals("in") || previous.equals("aceeasi")
                || previous.equals("o") && tokens.get(i - 2).endsWith("intr");
    }

    private boolean isEnding(int i) {
        return ENDING_WORDS.contains(tokens.get(i)) && !isNoun(i);
    }

    private boolean isNoun(int i) {
        String token = tokens.get(i);
        String previous = i == 0 ? "" : tokens.get(i - 1);
        String next = i + 1 == tokens.size() ? CLOSING : tokens.get(i + 1);
        if (token.equals(COPPER)) {
            return i > 0 && (next.equals(CLOSING) || LENGTHS.matcher(next).matches());
        }
        return NOUNS_LIKE_LINKS.contains(token) && (i == 0 || isQuantity(next) || isSeparator(next)
                || ProductNames.isLinkWord(next) && !next.equals("la")
                || token.equals(FLAX) && ProductNames.isLinkWord(previous)
                || token.equals("a") && previous.startsWith(VITAMIN));
    }

    private static boolean isSeparator(String token) {
        return token.equals(COMMA) || token.equals(PLUS) || token.equals(CLOSING) || AND_WORDS.contains(token);
    }

    private Stream<ProductTerm> terms() {
        return IntStream.range(0, tokens.size())
                .filter(i -> presences[i] != null)
                .mapToObj(i -> new ProductTerm(tokens.get(i), presenceAt(i)));
    }

    private Presence presenceAt(int i) {
        return presences[i] == Presence.ABSENT && CONTENT_WORDS.contains(tokens.get(i)) ? Presence.IMPLIED : presences[i];
    }

    private Stream<ProductTerm> impliedTerms() {
        Stream<ProductTerm> codes = IntStream.range(2, tokens.size())
                .filter(i -> (presences[i - 1] == Presence.PRESENT || TIMES_WORDS.contains(tokens.get(i - 1)))
                        && presences[i] == Presence.PRESENT
                        && tokens.get(i - 1).length() <= MAX_CODE_LETTERS
                        && tokens.get(i - 1).chars().allMatch(Character::isLetter)
                        && isCount(i))
                .mapToObj(i -> new ProductTerm(tokens.get(i - 1) + tokens.get(i), Presence.IMPLIED));
        Stream<ProductTerm> counts = tokens.stream()
                .map(COUNT::matcher)
                .filter(Matcher::matches)
                .map(count -> new ProductTerm(count.group().replace("x", ""), Presence.IMPLIED));
        Stream<ProductTerm> implied = Stream.concat(codes, counts);
        return isUnlabeledAlcoholFree
                ? Stream.concat(implied, Stream.of(new ProductTerm(ALCOHOL, Presence.ABSENT)))
                : implied;
    }

    private static boolean isIngredient(String token) {
        return SUBSTANCES.contains(token) || ALLERGENS.contains(token);
    }

    private static boolean isQuantity(String token) {
        return Character.isDigit(token.charAt(0)) || token.startsWith("-");
    }
}
