package com.buybeacon.backend.service;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class ShopNames {

    private static final Set<String> GENERIC_WORDS = Set.of(
            "magazin", "magazinul", "alimentar", "alimentara", "market", "minimarket",
            "supermarket", "hypermarket", "store", "shop", "nonstop", "non", "stop",
            "express", "extra", "city", "bacania", "carmangeria",
            "srl", "sa", "si", "and", "the", "de", "la");
    private static final Set<String> KINDS_OF_SHOP = Set.of(
            "farmacia", "farmacie", "drogherie", "drogheria", "parfumerie", "parfumeria", "cosmetice", "optica",
            "librarie", "libraria", "papetarie", "papetaria", "florarie", "floraria", "flori", "jucarii",
            "patiserie", "patiseria", "cofetarie", "cofetaria", "brutarie", "brutaria", "macelarie", "macelaria",
            "pescarie", "pescaria", "legume", "fructe", "aprozar", "produse", "tutun", "tutungerie", "chiosc",
            "pet", "petshop", "animale", "haine", "imbracaminte", "incaltaminte", "bijuterie", "bijuteria",
            "mobila", "electronice", "electrocasnice", "telefoane", "gsm", "feronerie", "bricolaj", "constructii",
            "materiale", "mic", "local", "pentru");
    private static final int MIN_DISTINCTIVE_LENGTH = 4;

    private ShopNames() {
    }

    static boolean overlap(String firstName, String secondName) {
        if (isWrittenTheSame(firstName, secondName)) {
            return true;
        }
        List<String> firstWords = distinctiveWords(firstName);
        List<String> secondWords = distinctiveWords(secondName);
        String first = String.join("", firstWords);
        String second = String.join("", secondWords);
        if (first.isEmpty() || second.isEmpty()) {
            return false;
        }
        if (first.equals(second)) {
            return true;
        }
        String shorter = first.length() <= second.length() ? first : second;
        String longer = shorter == first ? second : first;
        if (shorter.length() >= MIN_DISTINCTIVE_LENGTH && longer.contains(shorter)) {
            return true;
        }
        return firstWords.stream()
                .filter(word -> word.length() >= MIN_DISTINCTIVE_LENGTH)
                .anyMatch(secondWords::contains);
    }

    static boolean isShopOf(String storeName, String nameOnMap) {
        List<String> onMap = words(nameOnMap);
        if (ownWords(nameOnMap).isEmpty()) {
            return false;
        }
        return isWrittenTheSame(storeName, nameOnMap) || words(storeName).containsAll(onMap)
                && words(storeName).stream().noneMatch(word -> KINDS_OF_SHOP.contains(word) && !onMap.contains(word));
    }

    static boolean areSimilar(String firstName, String secondName) {
        List<String> first = ownWords(firstName);
        List<String> second = ownWords(secondName);
        if (first.isEmpty() || second.isEmpty()) {
            return isWrittenTheSame(firstName, secondName);
        }
        return isShopOf(firstName, secondName) || isShopOf(secondName, firstName)
                || isWrittenInside(firstName, secondName) || isWrittenInside(secondName, firstName)
                || overlap(String.join(" ", first), String.join(" ", second));
    }

    private static boolean isWrittenInside(String shorter, String longer) {
        String name = String.join("", words(shorter));
        return name.length() >= MIN_DISTINCTIVE_LENGTH && String.join("", words(longer)).contains(name);
    }

    private static boolean isWrittenTheSame(String firstName, String secondName) {
        String first = String.join("", words(firstName));
        return !first.isEmpty() && first.equals(String.join("", words(secondName)));
    }

    private static List<String> ownWords(String name) {
        return distinctiveWords(name).stream()
                .filter(word -> !KINDS_OF_SHOP.contains(word))
                .toList();
    }

    private static List<String> distinctiveWords(String name) {
        return words(name).stream()
                .filter(word -> !GENERIC_WORDS.contains(word))
                .toList();
    }

    private static List<String> words(String name) {
        if (name == null) {
            return List.of();
        }
        String folded = Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[-&'.]", "");
        return Arrays.stream(folded.split("[^\\p{L}\\p{N}]+"))
                .filter(word -> !word.isEmpty())
                .toList();
    }
}
