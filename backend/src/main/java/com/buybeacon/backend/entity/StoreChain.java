package com.buybeacon.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.List;

@Entity
@Table(name = "store_chains")
public class StoreChain {

    @Id
    @Column(length = 50)
    private String id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, length = 500)
    private String nameStarts;

    @Column(nullable = false, length = 500)
    private String osmTags;

    protected StoreChain() {
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public List<String> getNameStarts() {
        return List.of(nameStarts.split(","));
    }

    public List<String> getOsmTags() {
        return List.of(osmTags.split(","));
    }
}
