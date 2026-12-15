package com.buybeacon.backend.repository;

import com.buybeacon.backend.entity.ShopArea;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;

public interface ShopAreaRepository extends JpaRepository<ShopArea, Long> {

    Optional<ShopArea> findByCellXAndCellYAndOsmTags(int cellX, int cellY, String osmTags);

    long deleteByFetchedAtBefore(Instant limit);
}
