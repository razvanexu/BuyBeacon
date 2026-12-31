package com.buybeacon.backend.model;

import java.time.Instant;

public record StoreProduct(
        long storeId, String name, String normalizedName, String categoryId, boolean categoryChosen,
        Integer stock, Instant updatedAt) {

    public StoreProduct withoutStock(long otherStoreId, Instant time) {
        return new StoreProduct(otherStoreId, name, normalizedName, categoryId, categoryChosen, null, time);
    }
}
