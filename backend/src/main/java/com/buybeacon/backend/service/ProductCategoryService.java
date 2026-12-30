package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.ProductCategoryDisputeDto;
import com.buybeacon.backend.model.ExactCategory;
import com.buybeacon.backend.model.PlacesCategory;
import com.buybeacon.backend.model.ShopTypes;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface ProductCategoryService {

    /**
     * @return the PlacesCategory code for this product, if it has any submissions.
     */
    Optional<String> lookupCategory(String product);

    /**
     * @return the taxonomy category id for this product, if it has any submissions.
     */
    Optional<String> findTaxonomyId(String product);

    /**
     * @return the taxonomy category ids of the products that have any submissions.
     */
    Map<String, String> findTaxonomyIds(Collection<String> products);

    Optional<ExactCategory> findExactCategory(String product);

    ShopTypes findShopTypes(String product);

    /**
     * Records a category submission for a product.
     *
     * @throws com.buybeacon.backend.exception.ApiException if categoryCode isn't one of PlacesCategory's codes.
     */
    void saveCategory(String product, String categoryCode);

    void saveExactCategory(String product, String categoryId);

    List<ProductCategoryDisputeDto> findDisputes(int offset, int limit);

    List<ProductCategoryDisputeDto.Vote> findVotes(String product);

    void fixCategory(String product, String categoryId);

    void removeOverride(String product);

    void deleteVote(String product, long userId);

    /**
     * @return the fixed, closed list of categories a user can pick from.
     */
    List<PlacesCategory> listCategories();
}
