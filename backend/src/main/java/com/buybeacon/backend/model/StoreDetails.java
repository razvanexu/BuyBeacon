package com.buybeacon.backend.model;

import java.util.Objects;

public record StoreDetails(String name, String address, double latitude, double longitude, String shopId) {

    public boolean isSamePlaceAs(StoreDetails previous) {
        return address.equals(previous.address) && hasSamePositionAs(previous)
                && (previous.shopId == null || previous.shopId.equals(shopId));
    }

    public boolean hasSameMapShopAs(StoreDetails previous) {
        return hasSamePositionAs(previous) && Objects.equals(shopId, previous.shopId);
    }

    private boolean hasSamePositionAs(StoreDetails previous) {
        return latitude == previous.latitude && longitude == previous.longitude;
    }
}
