package com.buybeacon.backend.model;

public record PublicStore(
        long id, String name, double latitude, double longitude, String shopId, Integer stockDays) {

    public PublicStore(long id, String name, double latitude, double longitude, String shopId) {
        this(id, name, latitude, longitude, shopId, null);
    }
}
