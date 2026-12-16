package com.buybeacon.backend.repository;

import com.buybeacon.backend.entity.ShoppingListItem;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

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

    Optional<ShoppingListItem> findFirstByUserIdAndTargetShopShopIdOrderById(long userId, String shopId);
}
