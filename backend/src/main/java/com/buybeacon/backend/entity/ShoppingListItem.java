package com.buybeacon.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicUpdate;

import java.time.Instant;

@Entity
@DynamicUpdate
@Table(name = "shopping_list_items")
public class ShoppingListItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Long userId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String normalizedName;

    @Column(nullable = false)
    private boolean resolved;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Embedded
    private TargetShop targetShop;

    @ManyToOne
    @JoinColumn(name = "target_chain_id")
    private StoreChain targetChain;

    protected ShoppingListItem() {
    }

    public ShoppingListItem(Long userId, String name, String normalizedName, Instant createdAt) {
        this.userId = userId;
        this.name = name;
        this.normalizedName = normalizedName;
        this.createdAt = createdAt;
    }

    public void rename(String newName, String newNormalizedName) {
        this.name = newName;
        this.normalizedName = newNormalizedName;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getName() {
        return name;
    }

    public String getNormalizedName() {
        return normalizedName;
    }

    public boolean isResolved() {
        return resolved;
    }

    public void setResolved(boolean resolved) {
        this.resolved = resolved;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public TargetShop getTargetShop() {
        return targetShop;
    }

    public void setTargetShop(TargetShop targetShop) {
        this.targetShop = targetShop;
        if (targetShop != null) {
            this.targetChain = null;
        }
    }

    public StoreChain getTargetChain() {
        return targetChain;
    }

    public void setTargetChain(StoreChain targetChain) {
        this.targetChain = targetChain;
        if (targetChain != null) {
            this.targetShop = null;
        }
    }
}
