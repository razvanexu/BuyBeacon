package com.buybeacon.backend.service;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Component
class CategorySynonyms {

    private static final String FILE = "category_synonyms.csv";
    private static final String WHOLE_QUERY = "whole";
    private static final String ANYWHERE = "anywhere";

    private final List<Synonym> synonyms;

    CategorySynonyms() {
        this.synonyms = load();
    }

    List<String> apply(List<String> words) {
        return synonyms.stream()
                .filter(synonym -> synonym.matches(words))
                .findFirst()
                .map(synonym -> synonym.replaceIn(words))
                .orElse(words);
    }

    private static List<Synonym> load() {
        try {
            return new ClassPathResource(FILE).getContentAsString(StandardCharsets.UTF_8).lines()
                    .skip(1)
                    .filter(line -> !line.isBlank())
                    .map(CategorySynonyms::parse)
                    .sorted(Comparator.comparing((Synonym synonym) -> synonym.phrase().size()).reversed())
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read " + FILE, e);
        }
    }

    private static Synonym parse(String line) {
        String[] fields = line.split(";", -1);
        if (fields.length != 3 || fields[0].isBlank() || fields[1].isBlank()
                || !(fields[2].equals(WHOLE_QUERY) || fields[2].equals(ANYWHERE))) {
            throw new IllegalStateException("Invalid line in " + FILE + ": " + line);
        }
        return new Synonym(
                ProductNames.words(fields[0]), ProductNames.words(fields[1]), fields[2].equals(WHOLE_QUERY));
    }

    private record Synonym(List<String> phrase, List<String> replacement, boolean wholeQuery) {

        boolean matches(List<String> words) {
            return (!wholeQuery || words.size() == phrase.size())
                    && phrase.stream().allMatch(part -> words.stream().anyMatch(word -> isSame(part, word)));
        }

        List<String> replaceIn(List<String> words) {
            List<String> replaced = new ArrayList<>(replacement);
            words.stream()
                    .filter(word -> phrase.stream().noneMatch(part -> isSame(part, word)))
                    .forEach(replaced::add);
            return replaced;
        }

        private static boolean isSame(String part, String word) {
            return WordMatch.between(word, part).isSameProduct();
        }
    }
}
