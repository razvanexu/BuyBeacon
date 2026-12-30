package com.buybeacon.backend.repository;

import com.buybeacon.backend.model.PublicStore;
import com.buybeacon.backend.model.StoreProduct;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Repository
public class StoreProductRepository {

    private static final int BATCH_SIZE = 500;

    private final JdbcClient jdbc;
    private final JdbcTemplate jdbcTemplate;

    public StoreProductRepository(JdbcClient jdbc, JdbcTemplate jdbcTemplate) {
        this.jdbc = jdbc;
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<StoreProduct> findByStoreId(long storeId) {
        return jdbc.sql("""
                SELECT store_id, name, normalized_name, category_id, category_chosen, stock, updated_at
                FROM store_products WHERE store_id = :storeId ORDER BY id
                """).param("storeId", storeId).query((row, number) -> read(row)).list();
    }

    public Map<PublicStore, List<StoreProduct>> findPublicProducts(Collection<Long> storeIds) {
        if (storeIds.isEmpty()) {
            return Map.of();
        }
        Map<PublicStore, List<StoreProduct>> productsByStore = new LinkedHashMap<>();
        jdbc.sql("""
                SELECT s.id AS store_id, s.name AS store_name, s.latitude, s.longitude, s.shop_id, c.stock_days,
                       p.name, p.normalized_name, p.category_id, p.category_chosen, p.stock, p.updated_at
                FROM stores s
                JOIN companies c ON c.id = s.company_id
                LEFT JOIN store_products p ON p.store_id = s.id
                WHERE s.id IN (:storeIds) AND s.status = 'APPROVED' AND c.enabled
                  AND s.products_location_version = s.location_version
                ORDER BY s.id, p.id
                """).param("storeIds", storeIds).query(row -> {
            PublicStore store = new PublicStore(row.getLong("store_id"), row.getString("store_name"),
                    row.getDouble("latitude"), row.getDouble("longitude"), row.getString("shop_id"),
                    row.getObject("stock_days", Integer.class));
            List<StoreProduct> products = productsByStore.computeIfAbsent(store, key -> new ArrayList<>());
            if (row.getString("name") != null) {
                products.add(read(row));
            }
        });
        return productsByStore;
    }

    @Transactional
    public void replaceAll(long storeId, List<StoreProduct> products) {
        jdbc.sql("DELETE FROM store_products WHERE store_id = ?").param(storeId).update();
        jdbcTemplate.batchUpdate("""
                INSERT INTO store_products
                    (store_id, name, normalized_name, category_id, category_chosen, stock, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, products, BATCH_SIZE, (statement, product) -> write(statement, storeId, product));
    }

    private StoreProduct read(ResultSet row) throws SQLException {
        return new StoreProduct(
                row.getLong("store_id"), row.getString("name"), row.getString("normalized_name"),
                row.getString("category_id"), row.getBoolean("category_chosen"), row.getObject("stock", Integer.class),
                row.getObject("updated_at", OffsetDateTime.class).toInstant());
    }

    private void write(PreparedStatement statement, long storeId, StoreProduct product) throws SQLException {
        statement.setLong(1, storeId);
        statement.setString(2, product.name());
        statement.setString(3, product.normalizedName());
        statement.setString(4, product.categoryId());
        statement.setBoolean(5, product.categoryChosen());
        statement.setObject(6, product.stock(), Types.INTEGER);
        statement.setObject(7, product.updatedAt().atOffset(ZoneOffset.UTC));
    }
}
