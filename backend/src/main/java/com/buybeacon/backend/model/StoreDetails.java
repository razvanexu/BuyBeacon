package com.buybeacon.backend.model;

public record StoreDetails(String name, String address, double latitude, double longitude, String shopId) {

    public boolean isSamePlaceAs(StoreDetails previous) {
        return address.equals(previous.address)
                && latitude == previous.latitude && longitude == previous.longitude
                && (previous.shopId == null || previous.shopId.equals(shopId));
    }
}
