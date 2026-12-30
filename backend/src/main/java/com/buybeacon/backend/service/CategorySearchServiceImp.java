package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.CategorySuggestionDto;
import com.buybeacon.backend.entity.CategoryMapping;
import com.buybeacon.backend.repository.CategoryMappingRepository;
import com.buybeacon.backend.service.TaxonomyCatalog.Category;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class CategorySearchServiceImp implements CategorySearchService {

    private static final int MAX_SUGGESTIONS = 8;
    private static final int MAX_QUERY_WORDS = 6;
    private static final int MIN_SHORTENED_WORDS = 2;
    private static final double QUERY_WEIGHT = 0.6;
    private static final double CATEGORY_WEIGHT = 0.2;
    private static final double FIRST_WORD_WEIGHT = 0.2;
    private static final double LESS_LIKELY_PENALTY = 0.1;
    private static final double UNKNOWN_WORD_WEIGHT = 4.0;
    private static final double MAIN_WORD_FACTOR = 1.5;
    private static final double MIN_SCORE = 0.58;
    private static final Set<String> LESS_LIKELY_ROOTS = Set.of("ap", "bi", "lb", "ma", "vp");
    private static final Comparator<Match> BEST_FIRST = Comparator
            .comparingDouble(Match::score).reversed()
            .thenComparing(match -> !match.hasSameQualifiers())
            .thenComparing(match -> match.category().level())
            .thenComparing(match -> match.category().name().length())
            .thenComparing(match -> match.category().id());
    private static final Comparator<Category> LIKELIEST_FIRST = Comparator
            .comparing((Category category) -> LESS_LIKELY_ROOTS.contains(category.rootId()))
            .thenComparing(Category::level)
            .thenComparing(Category::id);

    private final TaxonomyCatalog catalog;
    private final CategoryMappingRepository mappingRepository;
    private final CategorySynonyms synonyms;

    public CategorySearchServiceImp(
            TaxonomyCatalog catalog, CategoryMappingRepository mappingRepository, CategorySynonyms synonyms) {
        this.catalog = catalog;
        this.mappingRepository = mappingRepository;
        this.synonyms = synonyms;
    }

    @Override
    public List<CategorySuggestionDto> search(String query) {
        if (query.length() > ProductNames.MAX_LENGTH) {
            return List.of();
        }
        return findMatches(query, searchableMappings(), false).stream()
                .map(match -> toSuggestion(match.category()))
                .toList();
    }

    @Override
    public Map<String, String> findBestCategories(Collection<String> products) {
        Map<String, Boolean> searchable = searchableMappings();
        Map<String, String> found = new HashMap<>();
        products.stream().distinct().forEach(product -> findMatches(product, searchable, true).stream()
                .findFirst()
                .ifPresent(match -> found.put(product, match.category().id())));
        return found;
    }

    @Override
    public Map<String, String> findCategoriesByName(Collection<String> names) {
        Map<String, String> found = new HashMap<>();
        findLikeliest(names, name -> catalog.findByName(name).stream())
                .forEach((name, categories) -> found.put(name, categories.getFirst()));
        return found;
    }

    @Override
    public Map<String, List<String>> findCategoriesByIdOrName(Collection<String> idsOrNames) {
        return findLikeliest(idsOrNames, idOrName -> Stream.concat(
                catalog.find(idOrName).stream(), catalog.findByName(idOrName).stream()));
    }

    private Map<String, List<String>> findLikeliest(
            Collection<String> texts, Function<String, Stream<Category>> findCategories) {
        Map<String, Boolean> searchable = searchableMappings();
        Map<String, List<String>> found = new HashMap<>();
        texts.stream().distinct().forEach(text -> {
            List<String> categories = findCategories.apply(text)
                    .filter(category -> isSearchable(category, searchable))
                    .sorted(LIKELIEST_FIRST)
                    .map(Category::id)
                    .toList();
            if (!categories.isEmpty()) {
                found.put(text, categories);
            }
        });
        return found;
    }

    private Map<String, Boolean> searchableMappings() {
        return mappingRepository.findAll().stream()
                .collect(Collectors.toMap(CategoryMapping::getCategoryId, CategoryMapping::isSearchable));
    }

    private List<Match> findMatches(String query, Map<String, Boolean> searchable, boolean certain) {
        List<ProductTerm> terms = ProductTerm.parse(query);
        List<String> allWords = ProductNames.words(query).stream().distinct().toList();
        List<String> words = (certain ? synonyms.applyToProduct(allWords) : allWords).stream()
                .limit(MAX_QUERY_WORDS).toList();
        List<Match> matches = findMatches(words, terms, searchable, certain);
        while (matches.isEmpty() && words.size() > MIN_SHORTENED_WORDS) {
            words = words.subList(0, words.size() - 1);
            matches = findMatches(words, terms, searchable, certain);
        }
        return matches;
    }

    private List<Match> findMatches(List<String> queryWords, List<ProductTerm> queryTerms,
                                    Map<String, Boolean> searchable, boolean certain) {
        List<String> words = certain ? queryWords : synonyms.apply(queryWords);
        if (words.isEmpty()) {
            return List.of();
        }
        List<Candidate> candidates = catalog.findWithSimilarWords(words).stream()
                .map(category -> compare(words, category))
                .filter(candidate -> candidate.hasMatch() && !candidate.category().contradicts(queryTerms)
                        && isSearchable(candidate.category(), searchable))
                .toList();
        double[] weights = weights(words, candidates, catalog.size());
        int mainWord = words.indexOf(ProductNames.mainWord(words).orElseThrow());
        return candidates.stream()
                .map(candidate -> new Match(
                        candidate.category(),
                        score(candidate, weights),
                        isNamedBy(words.getFirst(), candidate.category()),
                        candidate.category().hasOnlyQualifiersFrom(queryTerms),
                        candidate.hasSameWordAt(mainWord)))
                .filter(match -> !certain || match.hasSameQualifiers() && match.hasSameMainWord())
                .filter(match -> match.namedByMainWord() || match.score() >= MIN_SCORE)
                .sorted(BEST_FIRST)
                .limit(MAX_SUGGESTIONS)
                .toList();
    }

    private boolean isNamedBy(String mainWord, Category category) {
        return category.words().size() == 1
                && WordMatch.between(mainWord, category.words().getFirst()).isSameProduct();
    }

    private Candidate compare(List<String> words, Category category) {
        double[] queryQualities = new double[words.size()];
        double[] categoryQualities = new double[category.words().size()];
        for (int i = 0; i < queryQualities.length; i++) {
            for (int j = 0; j < categoryQualities.length; j++) {
                double quality = WordMatch.between(words.get(i), category.words().get(j)).quality();
                queryQualities[i] = Math.max(queryQualities[i], quality);
                categoryQualities[j] = Math.max(categoryQualities[j], quality);
            }
        }
        return new Candidate(category, queryQualities, categoryQualities);
    }

    private double[] weights(List<String> words, List<Candidate> candidates, int categoryCount) {
        double[] weights = new double[words.size()];
        for (int i = 0; i < weights.length; i++) {
            int index = i;
            long matches = candidates.stream().filter(candidate -> candidate.queryQualities()[index] > 0).count();
            if (matches > 0) {
                weights[i] = Math.log(1.0 + (double) categoryCount / matches);
            } else if (words.get(i).chars().noneMatch(Character::isDigit)) {
                weights[i] = UNKNOWN_WORD_WEIGHT;
            }
        }
        weights[0] *= MAIN_WORD_FACTOR;
        return weights;
    }

    private double score(Candidate candidate, double[] weights) {
        double matched = 0;
        for (int i = 0; i < weights.length; i++) {
            matched += weights[i] * candidate.queryQualities()[i];
        }
        double total = Arrays.stream(weights).sum();
        double score = QUERY_WEIGHT * (total == 0 ? 0 : matched / total)
                + CATEGORY_WEIGHT * Arrays.stream(candidate.categoryQualities()).average().orElse(0)
                + FIRST_WORD_WEIGHT * candidate.categoryQualities()[0];
        return LESS_LIKELY_ROOTS.contains(candidate.category().rootId()) ? score - LESS_LIKELY_PENALTY : score;
    }

    private boolean isSearchable(Category category, Map<String, Boolean> searchable) {
        if (TaxonomyServiceImp.GENERIC_CATEGORY.equals(category.id())) {
            return false;
        }
        Optional<Category> current = Optional.of(category);
        while (current.isPresent()) {
            Boolean own = searchable.get(current.get().id());
            if (own != null) {
                return own;
            }
            current = catalog.find(current.get().parentId());
        }
        return false;
    }

    private CategorySuggestionDto toSuggestion(Category category) {
        String parentName = catalog.find(category.parentId()).map(Category::name).orElse(null);
        return new CategorySuggestionDto(category.id(), category.name(), parentName);
    }

    private record Candidate(Category category, double[] queryQualities, double[] categoryQualities) {

        boolean hasMatch() {
            return Arrays.stream(queryQualities).anyMatch(quality -> quality > 0);
        }

        boolean hasSameWordAt(int index) {
            return queryQualities[index] >= WordMatch.SAME_STEM.quality();
        }
    }

    private record Match(Category category, double score, boolean namedByMainWord, boolean hasSameQualifiers,
                         boolean hasSameMainWord) {
    }
}
