package com.buybeacon.backend.service;

import com.buybeacon.backend.service.TaxonomyCatalog.Category;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Component
class ProductMatcher {

    private static final int MIN_EXACT_LEVEL = 2;
    private static final int MAX_SOLD_PRODUCTS = 20_000;

    private final TaxonomyCatalog catalog;
    private final Map<SoldName, Product> soldProducts = Collections.synchronizedMap(
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<SoldName, Product> eldest) {
                    return size() > MAX_SOLD_PRODUCTS;
                }
            });

    ProductMatcher(TaxonomyCatalog catalog) {
        this.catalog = catalog;
    }

    Product wantedProduct(String name, String categoryId) {
        return product(name, categoryId, false);
    }

    Product soldProduct(String name, String categoryId, boolean categoryChosen) {
        SoldName soldName = new SoldName(name, categoryId, categoryChosen);
        Product known = soldProducts.get(soldName);
        if (known == null) {
            known = product(name, categoryId, categoryChosen);
            soldProducts.put(soldName, known);
        }
        return known;
    }

    private Product product(String name, String categoryId, boolean categoryChosen) {
        List<ProductTerm> terms = ProductTerm.parse(name);
        Optional<Category> category = catalog.find(categoryId)
                .filter(found -> !TaxonomyServiceImp.GENERIC_CATEGORY.equals(found.id()));
        return new Product(ProductNames.mainWord(ProductNames.words(name)), terms, wordStarts(terms.stream()),
                wordStarts(terms.stream().filter(term -> term.isRequired() && term.hasOneStart())), category, categoryChosen,
                category.filter(found -> found.isNamed(terms)).isPresent());
    }

    private static Set<String> wordStarts(Stream<ProductTerm> terms) {
        return terms.map(ProductTerm::wordStarts).flatMap(Set::stream).collect(Collectors.toUnmodifiableSet());
    }

    boolean matches(Product wanted, Product sold) {
        if (wanted.mainWord().isEmpty() || wanted.terms().isEmpty() || sold.mainWord().isEmpty()) {
            return false;
        }
        if (wanted.namedLikeItsCategory() && sold.categoryChosen() && isKindOf(sold, wanted) && !areOpposite(wanted, sold)) {
            return true;
        }
        return sold.wordStarts().containsAll(wanted.requiredStarts())
                && wanted.terms().stream().filter(ProductTerm::isRequired).allMatch(term -> sold.terms().stream().anyMatch(term::isSameAs))
                && (haveCloseCategories(wanted, sold) || haveSameMainWord(wanted, sold) && mayShareDomain(wanted, sold));
    }

    private boolean areOpposite(Product wanted, Product sold) {
        return wanted.terms().stream().anyMatch(term -> sold.terms().stream().anyMatch(term::isOppositeOf));
    }

    private boolean isKindOf(Product sold, Product wanted) {
        return sold.category().isPresent()
                && (sold.category().get().isInside(wanted.category().orElseThrow()) || haveSameCategoryName(wanted, sold));
    }

    private boolean haveCloseCategories(Product first, Product second) {
        if (first.category().isEmpty() || second.category().isEmpty()) {
            return false;
        }
        Category one = first.category().get();
        Category other = second.category().get();
        return haveSameCategoryName(first, second)
                || other.level() >= MIN_EXACT_LEVEL && one.isInside(other)
                || one.level() >= MIN_EXACT_LEVEL && other.isInside(one);
    }

    private boolean haveSameCategoryName(Product first, Product second) {
        return first.category().map(Category::normalizedName)
                .equals(second.category().map(Category::normalizedName));
    }

    private boolean haveSameMainWord(Product first, Product second) {
        return WordMatch.between(first.mainWord().orElseThrow(), second.mainWord().orElseThrow()).isSameProduct();
    }

    private boolean mayShareDomain(Product first, Product second) {
        return first.category().isEmpty() || second.category().isEmpty()
                || first.category().get().rootId().equals(second.category().get().rootId());
    }

    private record SoldName(String name, String categoryId, boolean categoryChosen) {
    }

    record Product(Optional<String> mainWord, List<ProductTerm> terms, Set<String> wordStarts,
                   Set<String> requiredStarts, Optional<Category> category,
                   boolean categoryChosen, boolean namedLikeItsCategory) {
    }
}
