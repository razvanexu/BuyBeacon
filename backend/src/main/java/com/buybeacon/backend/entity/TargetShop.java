package com.buybeacon.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class TargetShop {

    @Column(name = "target_shop_id", length = 100)
    private String shopId;

    @Column(name = "target_shop_name")
    private String name;

    @Column(name = "target_shop_latitude")
    private Double latitude;

    @Column(name = "target_shop_longitude")
    private Double longitude;

    protected TargetShop() {
    }

    public TargetShop(String shopId, String name, double latitude, double longitude) {
        this.shopId = shopId;
        this.name = name;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public String getShopId() {
        return shopId;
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
