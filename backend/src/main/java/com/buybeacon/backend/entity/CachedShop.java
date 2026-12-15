package com.buybeacon.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class CachedShop {

    @Column(nullable = false, length = 100)
    private String sourceId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private double latitude;

    @Column(nullable = false)
    private double longitude;

    @Column(nullable = false)
    private String storeType;

    protected CachedShop() {
    }

    public CachedShop(String sourceId, String name, double latitude, double longitude, String storeType) {
        this.sourceId = sourceId;
        this.name = name;
        this.latitude = latitude;
        this.longitude = longitude;
        this.storeType = storeType;
    }

    public String getSourceId() {
        return sourceId;
    }

    public String getName() {
        return name;
    }

    public double getLatitude() {
        return latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    public String getStoreType() {
        return storeType;
    }
}
