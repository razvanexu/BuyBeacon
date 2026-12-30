package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.ProductCategoryDisputeDto;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.ExactCategory;
import com.buybeacon.backend.model.PlacesCategory;
import com.buybeacon.backend.repository.ProductCategoryVoteRepository;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class ProductCategoryServiceImp implements ProductCategoryService {

    private final ProductCategoryStore productCategoryStore;
    private final TaxonomyService taxonomyService;
    private final ProductCategoryVoteRepository votes;

    public ProductCategoryServiceImp(ProductCategoryStore productCategoryStore, TaxonomyService taxonomyService,
                                     ProductCategoryVoteRepository votes) {
        this.productCategoryStore = productCategoryStore;
        this.taxonomyService = taxonomyService;
        this.votes = votes;
    }

    @Override
    public Optional<String> lookupCategory(String product) {
        return findTaxonomyId(product)
                .map(taxonomyService::toPlacesCategory)
                .map(PlacesCategory::getCode);
    }

    @Override
    public Optional<String> findTaxonomyId(String product) {
        return product == null ? Optional.empty() : Optional.ofNullable(findTaxonomyIds(List.of(product)).get(product));
    }

    @Override
    public Map<String, String> findTaxonomyIds(Collection<String> products) {
        Map<String, List<String>> namesByProduct = new LinkedHashMap<>();
        products.forEach(product -> namesByProduct.put(product, namesOf(product)));
        Set<String> names = namesByProduct.values().stream().flatMap(List::stream).collect(Collectors.toSet());
        if (names.isEmpty()) {
            return Map.of();
        }
        Map<String, String> saved = new HashMap<>(
                votes.findEffectiveCategories(names, currentAccount().orElse(null)));
        Set<String> undecided = namesByProduct.values().stream()
                .flatMap(candidates -> candidates.stream().takeWhile(name -> !saved.containsKey(name)))
                .collect(Collectors.toSet());
        if (!undecided.isEmpty()) {
            saved.putAll(productCategoryStore.findCategories(undecided));
        }

        Map<String, String> categories = new HashMap<>();
        namesByProduct.forEach((product, candidates) -> candidates.stream()
                .filter(saved::containsKey)
                .findFirst()
                .ifPresent(name -> categories.put(product, saved.get(name))));
        return categories;
    }

    private static List<String> namesOf(String product) {
        String normalized = ProductNames.normalize(product);
        Stream<String> shorter = normalized.length() > ProductNames.MAX_LENGTH
                ? Stream.empty()
                : ProductTermParser.namesWithoutQuantities(normalized).stream();
        return Stream.concat(Stream.of(normalized), shorter)
                .filter(name -> !name.isEmpty() && name.indexOf('\0') < 0)
                .distinct()
                .toList();
    }

    @Override
    public Optional<ExactCategory> findExactCategory(String product) {
        return findTaxonomyId(product).flatMap(taxonomyService::findExactCategory);
    }

    @Override
    public void saveCategory(String product, String categoryCode) {
        String normalized = requireNormalizedName(product);
        PlacesCategory category = PlacesCategory.fromCode(categoryCode)
                .orElseThrow(() -> new ApiException(ErrorCode.UNKNOWN_CATEGORY,
                        "Unknown category code: " + categoryCode));
        saveChoice(normalized, category.getTaxonomyId());
    }

    @Override
    public void saveExactCategory(String product, String categoryId) {
        String normalized = requireNormalizedName(product);
        saveChoice(normalized, requireSearchableCategory(categoryId));
    }

    private void saveChoice(String normalized, String categoryId) {
        Optional<Long> account = currentAccount();
        if (account.isPresent()) {
            votes.saveVote(normalized, account.get(), categoryId);
        } else {
            productCategoryStore.save(normalized, categoryId);
        }
    }

    private Optional<Long> currentAccount() {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token) {
            return Optional.of(Long.valueOf(token.getToken().getSubject()));
        }
        return Optional.empty();
    }

    private String requireNormalizedName(String product) {
        if (product == null || product.isBlank()) {
            throw new ApiException(ErrorCode.PRODUCT_NAME_REQUIRED);
        }
        String normalized = ProductNames.normalize(product);
        if (normalized.isBlank()) throw new ApiException(ErrorCode.PRODUCT_NAME_REQUIRED);
        if (normalized.length() > 255) throw new ApiException(ErrorCode.PRODUCT_NAME_TOO_LONG);
        return normalized;
    }

    private String requireSearchableCategory(String categoryId) {
        if (categoryId == null) throw new ApiException(ErrorCode.UNKNOWN_CATEGORY);
        return taxonomyService.findExactCategory(categoryId)
                .filter(category -> taxonomyService.resolveShopTypes(category.id()).searchable())
                .orElseThrow(() -> new ApiException(ErrorCode.UNKNOWN_CATEGORY)).id();
    }

    @Override
    public List<ProductCategoryDisputeDto> findDisputes(int offset, int limit) {
        if (offset < 0 || limit < 1 || limit > 100) throw new ApiException(ErrorCode.MALFORMED_REQUEST);
        return votes.findDisputes(offset, limit);
    }

    @Override
    public List<ProductCategoryDisputeDto.Vote> findVotes(String product) {
        return votes.findVotes(requireNormalizedName(product));
    }

    @Override
    public void fixCategory(String product, String categoryId) {
        votes.fixCategory(requireNormalizedName(product), requireSearchableCategory(categoryId));
    }

    @Override
    public void removeOverride(String product) {
        votes.removeOverride(requireNormalizedName(product));
    }

    @Override
    public void deleteVote(String product, long userId) {
        votes.deleteVote(requireNormalizedName(product), userId);
    }

    @Override
    public List<PlacesCategory> listCategories() {
        return Arrays.asList(PlacesCategory.values());
    }
}
