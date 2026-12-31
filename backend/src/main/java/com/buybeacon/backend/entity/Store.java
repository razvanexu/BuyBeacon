package com.buybeacon.backend.entity;

import com.buybeacon.backend.model.ProductsVersion;
import com.buybeacon.backend.model.StoreDetails;
import com.buybeacon.backend.model.StoreStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.Formula;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "stores")
public class Store {

    public static final String OWN_ID_PREFIX = "store:";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "company_id", updatable = false)
    private Company company;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String address;

    @Column(nullable = false)
    private double latitude;

    @Column(nullable = false)
    private double longitude;

    @Column(length = 512)
    private String shopId;

    @Column(length = 512)
    private String approvedShopId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private StoreStatus status;

    @Column(length = 500)
    private String rejectionReason;

    @Column(nullable = false)
    private int locationVersion;

    private Integer productsLocationVersion;

    private Instant productsUploadedAt;

    @Formula("EXISTS (SELECT 1 FROM store_products p WHERE p.store_id = id)")
    private boolean hasProducts;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private int version;

    protected Store() {
    }

    public Store(Company company, StoreDetails details, Instant createdAt) {
        this.company = company;
        this.createdAt = createdAt;
        save(details, createdAt);
    }

    public void submit(StoreDetails details, Instant now) {
        if (!details.isSamePlaceAs(getDetails())) {
            locationVersion++;
        }
        save(details, now);
    }

    private void save(StoreDetails details, Instant now) {
        this.name = details.name();
        this.address = details.address();
        this.latitude = details.latitude();
        this.longitude = details.longitude();
        this.shopId = details.shopId();
        changeStatus(StoreStatus.PENDING, null, null, now);
    }

    public void approve(Instant now) {
        changeStatus(StoreStatus.APPROVED, shopId, null, now);
    }

    public void reject(String reason, Instant now) {
        changeStatus(StoreStatus.REJECTED, null, reason, now);
    }

    private void changeStatus(StoreStatus newStatus, String newApprovedShopId, String reason, Instant now) {
        this.status = newStatus;
        this.approvedShopId = newApprovedShopId;
        this.rejectionReason = reason;
        this.updatedAt = now;
    }

    public StoreDetails getDetails() {
        return new StoreDetails(name, address, latitude, longitude, shopId);
    }

    public boolean isPublic() {
        return status == StoreStatus.APPROVED && company.isEnabled();
    }

    public boolean isWaitingForReview() {
        return status == StoreStatus.PENDING && company.isEnabled();
    }

    public TargetShop toTargetShop() {
        return new TargetShop(shopId == null ? getOwnId() : shopId, name, latitude, longitude, id);
    }

    public String getOwnId() {
        return OWN_ID_PREFIX + id;
    }

    public Long getId() {
        return id;
    }

    public Company getCompany() {
        return company;
    }

    public String getShopId() {
        return shopId;
    }

    public StoreStatus getStatus() {
        return status;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public int getLocationVersion() {
        return locationVersion;
    }

    public ProductsVersion getProductsVersion() {
        return new ProductsVersion(locationVersion, productsUploadedAt);
    }

    public boolean hasProducts() {
        return hasProducts;
    }

    public Instant getProductsUploadedAt() {
        return productsUploadedAt;
    }

    public boolean areProductsOutdated() {
        return productsLocationVersion != null && productsLocationVersion != locationVersion;
    }

    public int getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
