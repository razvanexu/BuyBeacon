package com.buybeacon.backend.model;

import java.util.Arrays;
import java.util.Optional;

/**
 * Fixed, closed set of shop categories a user can pick when categorizing a new product.
 * Deliberately not free text: prevents duplicate/synonymous categories (e.g. two different
 * entries meaning "clothing store") and keeps stable category codes that can be mapped to both
 * Google Places types and OpenStreetMap retail tags.
 */
public enum PlacesCategory {
    SUPERMARKET("supermarket", "Alimentar", "fb"),
    HARDWARE_STORE("hardware_store", "Bricolaj", "ha"),
    PHARMACY("pharmacy", "Farmacie", "hb-1-16"),
    ELECTRONICS_STORE("electronics_store", "Electronice", "el"),
    CLOTHING_STORE("clothing_store", "Îmbrăcăminte", "aa"),
    PET_STORE("pet_store", "Animale de companie", "ap"),
    BOOK_STORE("book_store", "Cărți", "me-1"),
    STORE("store", "General / Altele", "na");

    private final String code;
    private final String label;
    private final String taxonomyId;

    PlacesCategory(String code, String label, String taxonomyId) {
        this.code = code;
        this.label = label;
        this.taxonomyId = taxonomyId;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public String getTaxonomyId() {
        return taxonomyId;
    }

    public static Optional<PlacesCategory> fromCode(String code) {
        for (PlacesCategory category : values()) {
            if (category.code.equalsIgnoreCase(code)) {
                return Optional.of(category);
            }
        }
        return Optional.empty();
    }

    public static Optional<PlacesCategory> fromTaxonomyId(String taxonomyId) {
        return Arrays.stream(values())
                .filter(category -> category.taxonomyId.equals(taxonomyId))
                .findFirst();
    }
}
