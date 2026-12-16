package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.CategorySuggestionDto;
import com.buybeacon.backend.entity.CategoryMapping;
import com.buybeacon.backend.entity.TaxonomyCategory;
import com.buybeacon.backend.repository.CategoryMappingRepository;
import com.buybeacon.backend.repository.TaxonomyCategoryRepository;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class CategorySearchServiceImp implements CategorySearchService {

    private static final int MAX_SUGGESTIONS = 8;
    private static final int MAX_QUERY_WORDS = 6;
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
            .thenComparing(match -> match.category().level())
            .thenComparing(match -> match.category().name().length())
            .thenComparing(match -> match.category().id());

    private final TaxonomyCategoryRepository categoryRepository;
    private final CategoryMappingRepository mappingRepository;
    private final CategorySynonyms synonyms;
    private volatile Map<String, Category> categories;

    public CategorySearchServiceImp(
            TaxonomyCategoryRepository categoryRepository, CategoryMappingRepository mappingRepository,
            CategorySynonyms synonyms) {
        this.categoryRepository = categoryRepository;
        this.mappingRepository = mappingRepository;
        this.synonyms = synonyms;
    }

    @Override
    public List<CategorySuggestionDto> search(String query) {
        List<String> words = synonyms.apply(
                ProductNames.words(query).stream().distinct().limit(MAX_QUERY_WORDS).toList());
        if (words.isEmpty()) {
            return List.of();
        }
        Map<String, Category> all = categories();
        Map<String, Boolean> searchable = mappingRepository.findAll().stream()
                .collect(Collectors.toMap(CategoryMapping::getCategoryId, CategoryMapping::isSearchable));

        List<Candidate> candidates = all.values().stream()
                .map(category -> compare(words, category))
                .filter(candidate -> candidate.hasMatch() && isSearchable(candidate.category(), all, searchable))
                .toList();
        double[] weights = weights(words, candidates, all.size());
        return candidates.stream()
                .map(candidate -> new Match(
                        candidate.category(),
                        score(candidate, weights),
                        isNamedBy(words.getFirst(), candidate.category())))
                .filter(match -> match.namedByMainWord() || match.score() >= MIN_SCORE)
                .sorted(BEST_FIRST)
                .limit(MAX_SUGGESTIONS)
                .map(match -> toSuggestion(match.category(), all))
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
        return LESS_LIKELY_ROOTS.contains(candidate.category().id().split("-")[0])
                ? score - LESS_LIKELY_PENALTY
                : score;
    }

    private boolean isSearchable(Category category, Map<String, Category> all, Map<String, Boolean> searchable) {
        if (TaxonomyServiceImp.GENERIC_CATEGORY.equals(category.id())) {
            return false;
        }
        Category current = category;
        while (current != null) {
            Boolean own = searchable.get(current.id());
            if (own != null) {
                return own;
            }
            current = current.parentId() == null ? null : all.get(current.parentId());
        }
        return false;
    }

    private CategorySuggestionDto toSuggestion(Category category, Map<String, Category> all) {
        String parentName = category.parentId() == null ? null : all.get(category.parentId()).name();
        return new CategorySuggestionDto(category.id(), category.name(), parentName);
    }

    private Map<String, Category> categories() {
        Map<String, Category> loaded = categories;
        if (loaded == null) {
            loaded = categoryRepository.findAll().stream()
                    .map(this::toCategory)
                    .filter(category -> !category.words().isEmpty())
                    .collect(Collectors.toMap(Category::id, Function.identity()));
            categories = loaded;
        }
        return loaded;
    }

    private Category toCategory(TaxonomyCategory category) {
        return new Category(category.getId(), category.getParentId(), category.getLevel(),
                category.getNameRo(), ProductNames.words(category.getNameRo()).stream().distinct().toList());
    }

    private record Category(String id, String parentId, int level, String name, List<String> words) {
    }

    private record Candidate(Category category, double[] queryQualities, double[] categoryQualities) {

        boolean hasMatch() {
            return Arrays.stream(queryQualities).anyMatch(quality -> quality > 0);
        }
    }

    private record Match(Category category, double score, boolean namedByMainWord) {
    }
}
