package com.buybeacon.backend.service;

import com.buybeacon.backend.entity.TaxonomyCategory;
import com.buybeacon.backend.repository.TaxonomyCategoryRepository;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

@Component
class TaxonomyCatalog {

    private static final Pattern DASHES = Pattern.compile("\\p{Pd}");
    private static final Pattern QUOTES = Pattern.compile("[\\p{Pi}\\p{Pf}\\u201e]");

    private final TaxonomyCategoryRepository categoryRepository;
    private volatile Categories categories;

    TaxonomyCatalog(TaxonomyCategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    Optional<Category> find(String id) {
        return id == null ? Optional.empty() : Optional.ofNullable(categories().byId().get(id));
    }

    List<Category> findByName(String name) {
        return categories().byName().getOrDefault(typedName(name), List.of());
    }

    private static String typedName(String name) {
        String typed = DASHES.matcher(ProductNames.normalize(ProductNames.clean(name))).replaceAll("-");
        return QUOTES.matcher(typed).replaceAll("\"");
    }

    Set<Category> findWithSimilarWords(Collection<String> words) {
        Set<Category> found = new LinkedHashSet<>();
        words.stream().map(WordMatch::wordStarts).flatMap(Set::stream).forEach(start -> found.addAll(
                categories().byWordStart().getOrDefault(start, Set.of())));
        return found;
    }

    int size() {
        return categories().byId().size();
    }

    private Categories categories() {
        Categories loaded = categories;
        if (loaded == null) {
            loaded = load();
            categories = loaded;
        }
        return loaded;
    }

    private Categories load() {
        Map<String, Category> byId = new HashMap<>();
        Map<String, List<Category>> byName = new HashMap<>();
        Map<String, Set<Category>> byWordStart = new HashMap<>();
        for (TaxonomyCategory saved : categoryRepository.findAll()) {
            Category category = Category.from(saved);
            byId.put(category.id(), category);
            byName.computeIfAbsent(category.normalizedName(), name -> new ArrayList<>()).add(category);
            category.words().forEach(word -> byWordStart
                    .computeIfAbsent(WordMatch.wordStart(word), start -> new LinkedHashSet<>()).add(category));
        }
        return new Categories(byId, byName, byWordStart);
    }

    record Category(String id, String parentId, int level, String name, String normalizedName,
                    List<String> words, List<ProductTerm> terms) {

        static Category from(TaxonomyCategory category) {
            String name = category.getNameRo();
            return new Category(category.getId(), category.getParentId(), category.getLevel(), name,
                    typedName(name), ProductNames.words(name).stream().distinct().toList(),
                    ProductTerm.parse(name));
        }

        boolean isNamed(List<ProductTerm> productTerms) {
            List<ProductTerm> required = required(productTerms);
            return required.size() == required(terms).size()
                    && required.stream().allMatch(term -> terms.stream().anyMatch(term::isSameAs));
        }

        private static List<ProductTerm> required(List<ProductTerm> terms) {
            return terms.stream().filter(ProductTerm::isRequired).toList();
        }

        boolean hasOnlyQualifiersFrom(List<ProductTerm> productTerms) {
            return terms.stream()
                    .filter(ProductTerm::isQualifier)
                    .allMatch(term -> productTerms.stream().anyMatch(term::isSameAs));
        }

        boolean contradicts(List<ProductTerm> productTerms) {
            return productTerms.stream().anyMatch(term -> terms.stream().anyMatch(term::isOppositeOf)
                    && terms.stream().noneMatch(term::isSameAs));
        }

        String rootId() {
            return id.split("-")[0];
        }

        boolean isInside(Category other) {
            return id.equals(other.id) || id.startsWith(other.id + "-");
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Category category && category.id.equals(id);
        }

        @Override
        public int hashCode() {
            return id.hashCode();
        }
    }

    private record Categories(Map<String, Category> byId, Map<String, List<Category>> byName,
                              Map<String, Set<Category>> byWordStart) {
    }
}
