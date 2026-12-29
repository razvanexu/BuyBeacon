package com.buybeacon.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class TargetShop {

    @Column(name = "target_shop_id", length = 512)
    private String shopId;

    @Column(name = "target_shop_name")
    private String name;

    @Column(name = "target_shop_latitude")
    private Double latitude;

    @Column(name = "target_shop_longitude")
    private Double longitude;

    @Column(name = "target_store_id")
    private Long storeId;

    protected TargetShop() {
    }

    public TargetShop(String shopId, String name, double latitude, double longitude) {
        this(shopId, name, latitude, longitude, null);
    }

    public TargetShop(String shopId, String name, double latitude, double longitude, Long storeId) {
        this.storeId = storeId;
        this.shopId = shopId;
        this.name = name;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public String getShopId() {
        return shopId;
    }

    public Long getStoreId() {
        return storeId;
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
}
