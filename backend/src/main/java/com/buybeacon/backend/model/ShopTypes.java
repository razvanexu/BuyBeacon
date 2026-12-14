package com.buybeacon.backend.model;

import java.util.List;

public record ShopTypes(
        boolean searchable,
        List<String> osmTags,
        List<String> placesTypes,
        List<String> placesKeywords
) {
}
