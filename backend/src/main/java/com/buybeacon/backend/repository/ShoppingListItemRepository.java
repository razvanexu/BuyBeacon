package com.buybeacon.backend.repository;

import com.buybeacon.backend.entity.ShoppingListItem;
import com.buybeacon.backend.entity.Store;
import com.buybeacon.backend.entity.TargetShop;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ShoppingListItemRepository extends JpaRepository<ShoppingListItem, Long> {

    @EntityGraph(attributePaths = "targetChain")
    List<ShoppingListItem> findByUserIdOrderById(long userId);

    Optional<ShoppingListItem> findByIdAndUserId(long id, long userId);

    Optional<ShoppingListItem> findByUserIdAndNormalizedName(long userId, String normalizedName);

    int countByUserId(long userId);

    long deleteByIdAndUserId(long id, long userId);

    boolean existsByIdAndUserId(Long id, Long userId);

    List<ShoppingListItem> findByUserIdAndTargetShopShopIdOrderById(long userId, String shopId);

    default void updateTargetStore(Store store) {
        TargetShop shop = store.toTargetShop();
        updateTargetStore(store.getId(), shop.getShopId(), shop.getName(), shop.getLatitude(), shop.getLongitude());
    }

    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE ShoppingListItem i
            SET i.targetShop.shopId = :shopId, i.targetShop.name = :name,
                i.targetShop.latitude = :latitude, i.targetShop.longitude = :longitude
            WHERE i.targetShop.storeId = :storeId""")
    void updateTargetStore(@Param("storeId") long storeId, @Param("shopId") String shopId,
                           @Param("name") String name, @Param("latitude") double latitude,
                           @Param("longitude") double longitude);

    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE ShoppingListItem i
            SET i.targetShop.shopId = NULL, i.targetShop.name = NULL, i.targetShop.latitude = NULL,
                i.targetShop.longitude = NULL, i.targetShop.storeId = NULL
            WHERE i.targetShop.shopId IN :shopIds""")
    void clearTargetShops(@Param("shopIds") Collection<String> shopIds);
}
