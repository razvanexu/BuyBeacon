package com.buybeacon.backend.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "shop_area_cache")
public class ShopArea {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "cell_x", nullable = false, updatable = false)
    private int cellX;

    @Column(name = "cell_y", nullable = false, updatable = false)
    private int cellY;

    @Column(nullable = false, updatable = false, length = 500)
    private String osmTags;

    @Column(nullable = false)
    private int radiusMeters;

    @Column(nullable = false)
    private Instant fetchedAt;

    @ElementCollection
    @CollectionTable(name = "cached_shops", joinColumns = @JoinColumn(name = "area_id"))
    private List<CachedShop> shops = new ArrayList<>();

    protected ShopArea() {
    }

    public ShopArea(int cellX, int cellY, String osmTags) {
        this.cellX = cellX;
        this.cellY = cellY;
        this.osmTags = osmTags;
    }

    public void refresh(int newRadiusMeters, Instant newFetchedAt, List<CachedShop> newShops) {
        this.radiusMeters = newRadiusMeters;
        this.fetchedAt = newFetchedAt;
        this.shops.clear();
        this.shops.addAll(newShops);
    }

    public int getRadiusMeters() {
        return radiusMeters;
    }

    public Instant getFetchedAt() {
        return fetchedAt;
    }

    public List<CachedShop> getShops() {
        return shops;
    }
}
