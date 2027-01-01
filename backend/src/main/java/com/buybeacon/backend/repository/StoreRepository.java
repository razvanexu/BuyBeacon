package com.buybeacon.backend.repository;

import com.buybeacon.backend.entity.Store;
import com.buybeacon.backend.model.ProductsVersion;
import com.buybeacon.backend.model.PublicStore;
import com.buybeacon.backend.model.StoreDetails;
import com.buybeacon.backend.model.StoreStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StoreRepository extends JpaRepository<Store, Long> {

    @EntityGraph(attributePaths = {"company", "manager"})
    List<Store> findAllByOrderById();

    @EntityGraph(attributePaths = {"company", "manager"})
    List<Store> findByStatusOrderById(StoreStatus status);

    @EntityGraph(attributePaths = "manager")
    List<Store> findByCompanyIdOrderById(long companyId);

    @EntityGraph(attributePaths = "manager")
    List<Store> findByManagerIdOrderById(long managerId);

    boolean existsByIdAndCompanyId(long id, long companyId);

    boolean existsByIdAndManagerId(long id, long managerId);

    boolean existsByIdAndApiKeyHashIsNotNull(long id);

    @Query("""
            SELECT new com.buybeacon.backend.model.ProductsVersion(s.locationVersion, s.productsUploadedAt)
            FROM Store s WHERE s.id = :id AND s.company.id = :companyId""")
    Optional<ProductsVersion> findProductsVersion(@Param("id") long id, @Param("companyId") long companyId);

    @Query("""
            SELECT new com.buybeacon.backend.model.StoreDetails(s.name, s.address, s.latitude, s.longitude, s.shopId)
            FROM Store s WHERE s.id = :id AND s.company.id = :companyId""")
    Optional<StoreDetails> findDetails(@Param("id") long id, @Param("companyId") long companyId);

    boolean existsByActiveShopIdAndCompanyEnabledTrue(String shopId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Store s WHERE s.shopId = :shopId OR s.id IN :ids ORDER BY s.id")
    List<Store> findByShopIdOrIdsForUpdate(@Param("shopId") String shopId, @Param("ids") Collection<Long> ids);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE Store s
            SET s.productsLocationVersion = s.locationVersion, s.productsUploadedAt = :uploadedAt
            WHERE s.id = :id""")
    void saveProductUpload(@Param("id") long id, @Param("uploadedAt") Instant uploadedAt);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Store s SET s.apiKeyHash = :keyHash, s.apiKeyCreatedAt = :createdAt WHERE s.id = :id")
    void saveApiKey(@Param("id") long id, @Param("keyHash") String keyHash, @Param("createdAt") Instant createdAt);

    @EntityGraph(attributePaths = "company")
    Optional<Store> findByApiKeyHash(String apiKeyHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Store s WHERE s.apiKeyHash = :keyHash")
    Optional<Store> findByApiKeyHashForUpdate(@Param("keyHash") String keyHash);

    @Query("""
            SELECT s FROM Store s
            WHERE s.status = com.buybeacon.backend.model.StoreStatus.ACTIVE AND s.company.enabled = true
              AND s.productsLocationVersion = s.locationVersion AND s.latitude BETWEEN :south AND :north
            ORDER BY s.id""")
    List<Store> findStoresWithPublicProducts(@Param("south") double south, @Param("north") double north);

    @Query("""
            SELECT s.id FROM Store s
            WHERE (s.activeShopId IN :shopIds OR s.id IN :ids)
              AND s.status = com.buybeacon.backend.model.StoreStatus.ACTIVE AND s.company.enabled = true
              AND s.productsLocationVersion = s.locationVersion
            ORDER BY s.id""")
    List<Long> findIdsWithPublicProducts(
            @Param("shopIds") Collection<String> shopIds, @Param("ids") Collection<Long> ids, Limit limit);

    @Query("""
            SELECT new com.buybeacon.backend.model.PublicStore(s.id, s.name, s.latitude, s.longitude, s.activeShopId)
            FROM Store s WHERE s.activeShopId IN :shopIds AND s.company.enabled = true""")
    List<PublicStore> findPublicStores(@Param("shopIds") Collection<String> shopIds);

    Optional<Store> findByCompanyIdAndShopId(long companyId, String shopId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Store s WHERE s.company.id = :companyId ORDER BY s.id")
    List<Store> findByCompanyIdForUpdate(@Param("companyId") long companyId);

    Optional<Store> findByActiveShopId(String shopId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Store s WHERE s.id = :id")
    Optional<Store> findByIdForUpdate(@Param("id") long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Store s WHERE s.id = :id AND s.company.id = :companyId")
    Optional<Store> findByIdAndCompanyIdForUpdate(@Param("id") long id, @Param("companyId") long companyId);
}
