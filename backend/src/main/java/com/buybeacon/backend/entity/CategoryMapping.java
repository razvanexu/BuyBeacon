package com.buybeacon.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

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
}
