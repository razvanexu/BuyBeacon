package com.buybeacon.backend.service;

import com.buybeacon.backend.entity.CategoryMapping;
import com.buybeacon.backend.model.PlacesSearchStatistics;
import com.buybeacon.backend.model.ShopTypes;
import com.buybeacon.backend.repository.CategoryMappingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.Optional;

@Service
public class PlacesStatisticsServiceImp implements PlacesStatisticsService {

    private static final ZoneId ZONE = ZoneId.of("Europe/Bucharest");
    private static final Logger logger = LoggerFactory.getLogger(PlacesStatisticsServiceImp.class);

    private final JdbcTemplate jdbcTemplate;
    private final CategoryMappingRepository mappingRepository;

    public PlacesStatisticsServiceImp(JdbcTemplate jdbcTemplate, CategoryMappingRepository mappingRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.mappingRepository = mappingRepository;
    }

    @Override
    public void record(ShopTypes shopTypes, PlacesSearchStatistics statistics) {
        try {
            Optional<String> categoryId = findCategoryId(shopTypes);
            if (categoryId.isEmpty()) {
                logger.warn("No category mapping matches the search, its statistics are not saved");
                return;
            }
            save(LocalDate.now(ZONE), categoryId.get(), statistics);
        } catch (Exception e) {
            logger.warn("Could not save the Places statistics: {}", e.getMessage());
        }
    }

    private Optional<String> findCategoryId(ShopTypes shopTypes) {
        return mappingRepository.findAll().stream()
                .filter(mapping -> mapping.toShopTypes().equals(shopTypes))
                .map(CategoryMapping::getCategoryId)
                .min(Comparator.naturalOrder());
    }

    private void save(LocalDate day, String categoryId, PlacesSearchStatistics statistics) {
        if (add(day, categoryId, statistics)) {
            return;
        }
        try {
            insert(day, categoryId, statistics);
        } catch (DuplicateKeyException e) {
            add(day, categoryId, statistics);
        }
    }

    private boolean add(LocalDate day, String categoryId, PlacesSearchStatistics statistics) {
        return jdbcTemplate.update("""
                        UPDATE places_category_usage
                        SET searches = searches + 1,
                            places_searches = places_searches + ?,
                            type_calls = type_calls + ?,
                            keyword_calls = keyword_calls + ?,
                            type_new_shops = type_new_shops + ?,
                            keyword_new_shops = keyword_new_shops + ?,
                            blocked_calls = blocked_calls + ?,
                            errors = errors + ?,
                            places_duration_ms = places_duration_ms + ?
                        WHERE usage_date = ? AND category_id = ?
                        """,
                statistics.placesNeeded() ? 1 : 0, statistics.typeCalls(), statistics.keywordCalls(),
                statistics.typeNewShops(), statistics.keywordNewShops(), statistics.blockedCalls(),
                statistics.errors(), statistics.placesDurationMs(), day, categoryId) == 1;
    }

    private void insert(LocalDate day, String categoryId, PlacesSearchStatistics statistics) {
        jdbcTemplate.update("""
                        INSERT INTO places_category_usage (
                            usage_date, category_id, searches, places_searches, type_calls, keyword_calls,
                            type_new_shops, keyword_new_shops, blocked_calls, errors, places_duration_ms)
                        VALUES (?, ?, 1, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                day, categoryId, statistics.placesNeeded() ? 1 : 0, statistics.typeCalls(),
                statistics.keywordCalls(), statistics.typeNewShops(), statistics.keywordNewShops(),
                statistics.blockedCalls(), statistics.errors(), statistics.placesDurationMs());
    }
}
