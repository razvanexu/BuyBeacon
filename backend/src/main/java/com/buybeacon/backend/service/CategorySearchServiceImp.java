package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.CategorySuggestionDto;
import com.buybeacon.backend.entity.CategoryMapping;
import com.buybeacon.backend.entity.TaxonomyCategory;
import com.buybeacon.backend.repository.CategoryMappingRepository;
import com.buybeacon.backend.repository.TaxonomyCategoryRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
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
    private static final int MIN_STEM_WORD_LENGTH = 4;
    private static final int MAX_ENDING_LENGTH = 3;
    private static final int NO_MATCH = -1;
    private static final int SAME_WORD = 0;
    private static final int SAME_STEM = 1;
    private static final int SAME_START = 2;
    private static final Set<String> LINK_WORDS =
            Set.of("a", "al", "ale", "cu", "de", "din", "in", "la", "pe", "pentru", "sau", "si");
    private static final Set<String> LESS_LIKELY_ROOTS = Set.of("ap", "bi", "ma", "vp");
    private static final Comparator<Match> BEST_FIRST = Comparator
            .comparing(Match::onlySameStart)
            .thenComparing(Match::lessLikely)
            .thenComparing(Match::hasOtherWords)
            .thenComparing(Match::startsDifferently)
            .thenComparing(Match::difference)
            .thenComparing(match -> match.category().level())
            .thenComparing(match -> match.category().words().size())
            .thenComparing(match -> match.category().id());

    private final TaxonomyCategoryRepository categoryRepository;
    private final CategoryMappingRepository mappingRepository;
    private volatile Map<String, Category> categories;

    public CategorySearchServiceImp(
            TaxonomyCategoryRepository categoryRepository, CategoryMappingRepository mappingRepository) {
        this.categoryRepository = categoryRepository;
        this.mappingRepository = mappingRepository;
    }

    @Override
    public List<CategorySuggestionDto> search(String query) {
        List<String> words = words(query).stream().distinct().limit(MAX_QUERY_WORDS).toList();
        if (words.isEmpty()) {
            return List.of();
        }
        Map<String, Category> all = categories();
        Map<String, Boolean> searchable = mappingRepository.findAll().stream()
                .collect(Collectors.toMap(CategoryMapping::getCategoryId, CategoryMapping::isSearchable));

        List<CategorySuggestionDto> suggestions = search(words, all, searchable);
        return suggestions.isEmpty() && words.size() > 1
                ? search(words.subList(0, 1), all, searchable)
                : suggestions;
    }

    private List<CategorySuggestionDto> search(
            List<String> words, Map<String, Category> all, Map<String, Boolean> searchable) {
        List<Match> matches = new ArrayList<>();
        for (Category category : all.values()) {
            Match match = match(words, category);
            if (match != null && isSearchable(category, all, searchable)) {
                matches.add(match);
            }
        }
        return matches.stream()
                .sorted(BEST_FIRST)
                .limit(MAX_SUGGESTIONS)
                .map(match -> toSuggestion(match.category(), all))
                .toList();
    }

    private Match match(List<String> words, Category category) {
        int worst = SAME_WORD;
        for (String word : words) {
            int best = NO_MATCH;
            for (String categoryWord : category.words()) {
                int difference = compare(word, categoryWord);
                if (difference != NO_MATCH && (best == NO_MATCH || difference < best)) {
                    best = difference;
                }
            }
            if (best == NO_MATCH) {
                return null;
            }
            worst = Math.max(worst, best);
        }
        return new Match(
                category,
                worst == SAME_START,
                LESS_LIKELY_ROOTS.contains(category.id().split("-")[0]),
                category.words().size() != words.size(),
                compare(words.getFirst(), category.words().getFirst()) == NO_MATCH,
                worst);
    }

    private int compare(String word, String categoryWord) {
        if (categoryWord.equals(word)) {
            return SAME_WORD;
        }
        String stem = word.length() >= MIN_STEM_WORD_LENGTH ? word.substring(0, word.length() - 1) : word;
        if (stem.length() >= MIN_STEM_WORD_LENGTH - 1 && categoryWord.startsWith(stem)
                && categoryWord.length() - word.length() <= MAX_ENDING_LENGTH) {
            return SAME_STEM;
        }
        return word.length() >= MIN_STEM_WORD_LENGTH - 1 && categoryWord.startsWith(word) ? SAME_START : NO_MATCH;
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
                category.getNameRo(), words(category.getNameRo()));
    }

    private List<String> words(String text) {
        return Arrays.stream(ProductNames.normalize(text).split("[^\\p{L}\\p{N}]+"))
                .filter(word -> !word.isEmpty() && !LINK_WORDS.contains(word))
                .toList();
    }

    private record Category(String id, String parentId, int level, String name, List<String> words) {
    }

    private record Match(Category category, boolean onlySameStart, boolean lessLikely, boolean hasOtherWords,
                         boolean startsDifferently, int difference) {
    }
}
