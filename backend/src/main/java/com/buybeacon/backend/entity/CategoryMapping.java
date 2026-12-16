package com.buybeacon.backend.entity;

import com.buybeacon.backend.model.ShopTypes;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.List;

@Entity
@Table(name = "category_mappings")
public class CategoryMapping {

    @Id
    @Column(length = 50)
    private String categoryId;

    @Column(nullable = false)
    private boolean searchable;

    @Column(nullable = false, length = 500)
    private String osmTags;

    @Column(nullable = false)
    private String placesTypes;

    @Column(nullable = false)
    private String placesKeywords;

    protected CategoryMapping() {
    }

    public CategoryMapping(String categoryId, ShopTypes shopTypes) {
        this.categoryId = categoryId;
        this.searchable = shopTypes.searchable();
        this.osmTags = String.join(",", shopTypes.osmTags());
        this.placesTypes = String.join(",", shopTypes.placesTypes());
        this.placesKeywords = String.join(",", shopTypes.placesKeywords());
    }

    public String getCategoryId() {
        return categoryId;
    }

    public boolean isSearchable() {
        return searchable;
    }

    public String getOsmTags() {
        return osmTags;
    }

    public String getPlacesTypes() {
        return placesTypes;
    }

    public String getPlacesKeywords() {
        return placesKeywords;
    }

    public ShopTypes toShopTypes() {
        return new ShopTypes(searchable, split(osmTags), split(placesTypes), split(placesKeywords));
    }

    private static List<String> split(String values) {
        return values.isEmpty() ? List.of() : List.of(values.split(","));
    }
}
