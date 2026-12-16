package com.buybeacon.backend.repository;

import com.buybeacon.backend.entity.CachedShop;
import com.buybeacon.backend.entity.ShopArea;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ShopAreaRepository extends JpaRepository<ShopArea, Long> {

    Optional<ShopArea> findByCellXAndCellYAndOsmTags(int cellX, int cellY, String osmTags);

    @Query("SELECT shop FROM ShopArea area JOIN area.shops shop WHERE shop.sourceId = :sourceId "
            + "ORDER BY area.fetchedAt DESC")
    List<CachedShop> findShops(String sourceId, Limit limit);

    long deleteByFetchedAtBefore(Instant limit);
}
