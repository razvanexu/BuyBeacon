package com.buybeacon.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "taxonomy_categories")
public class TaxonomyCategory {

    @Id
    @Column(length = 50)
    private String id;

    @Column(length = 50)
    private String parentId;

    @Column(nullable = false)
    private int level;

    @Column(nullable = false)
    private String nameRo;

    @Column(nullable = false)
    private String nameEn;

    @Column(length = 20)
    private String googleId;

    protected TaxonomyCategory() {
    }

    public String getId() {
        return id;
    }

    public String getParentId() {
        return parentId;
    }

    public int getLevel() {
        return level;
    }

    public String getNameRo() {
        return nameRo;
    }

    public String getNameEn() {
        return nameEn;
    }

    public String getGoogleId() {
        return googleId;
    }
}
