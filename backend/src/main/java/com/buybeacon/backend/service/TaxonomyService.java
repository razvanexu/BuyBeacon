package com.buybeacon.backend.service;

import com.buybeacon.backend.model.PlacesCategory;
import com.buybeacon.backend.model.ShopTypes;

public interface TaxonomyService {

    ShopTypes resolveShopTypes(String categoryId);

    PlacesCategory toPlacesCategory(String categoryId);
}
