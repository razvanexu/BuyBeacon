package com.buybeacon.backend.service;

import com.buybeacon.backend.model.ExactCategory;
import com.buybeacon.backend.model.PlacesCategory;
import com.buybeacon.backend.model.ShopTypes;

import java.util.Optional;

public interface TaxonomyService {

    ShopTypes resolveShopTypes(String categoryId);

    PlacesCategory toPlacesCategory(String categoryId);

    Optional<ExactCategory> findExactCategory(String categoryId);
}
