package com.buybeacon.backend.repository;

import com.buybeacon.backend.dto.ProductCategoryDisputeDto;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class ProductCategoryVoteRepository {
    private final JdbcClient jdbc;

    public ProductCategoryVoteRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, String> findEffectiveCategories(Collection<String> products, Long userId) {
        Map<String, String> categories = new HashMap<>();
        jdbc.sql("""
                SELECT normalized_product, category_id, 1 AS priority FROM product_category_vote
                WHERE normalized_product IN (:products) AND user_id = :userId
                UNION ALL
                SELECT normalized_product, category_id, 2 FROM product_category_override
                WHERE normalized_product IN (:products)
                UNION ALL
                SELECT normalized_product, category_id, 3 FROM product_category_consensus
                WHERE normalized_product IN (:products)
                ORDER BY priority
                """).param("products", products).param("userId", userId)
                .query(row -> {
                    categories.putIfAbsent(row.getString("normalized_product"), row.getString("category_id"));
                });
        return categories;
    }

    private List<String> findLeadingCategories(String product) {
        return jdbc.sql("""
                SELECT category_id FROM (
                    SELECT category_id, MIN(submitted_at) AS first_vote,
                           DENSE_RANK() OVER (ORDER BY COUNT(*) DESC) AS vote_rank
                    FROM product_category_vote WHERE normalized_product = ?
                    GROUP BY category_id
                ) rankings WHERE vote_rank = 1 ORDER BY first_vote, category_id
                """).param(product).query(String.class).list();
    }

    @Transactional
    public void saveVote(String product, long userId, String categoryId) {
        lockVotes();
        int updated = jdbc.sql("""
                UPDATE product_category_vote SET category_id = ?,
                    submitted_at = CASE WHEN category_id = ? THEN submitted_at ELSE CURRENT_TIMESTAMP END
                WHERE normalized_product = ? AND user_id = ?
                """).params(categoryId, categoryId, product, userId).update();
        if (updated == 0) {
            jdbc.sql("""
                    INSERT INTO product_category_vote (normalized_product, user_id, category_id) VALUES (?, ?, ?)
                    """).params(product, userId, categoryId).update();
        }
        updateConsensus(product);
    }

    public List<ProductCategoryDisputeDto> findDisputes(int offset, int limit) {
        return jdbc.sql("""
                SELECT v.normalized_product, COUNT(DISTINCT v.category_id) AS category_count,
                       COUNT(*) AS vote_count, o.category_id AS fixed_category
                FROM product_category_vote v
                LEFT JOIN product_category_override o ON o.normalized_product = v.normalized_product
                GROUP BY v.normalized_product, o.category_id
                HAVING COUNT(DISTINCT v.category_id) > 1
                ORDER BY v.normalized_product LIMIT ? OFFSET ?
                """).params(limit, offset).query((rs, row) -> new ProductCategoryDisputeDto(
                rs.getString("normalized_product"), rs.getInt("category_count"),
                rs.getLong("vote_count"), rs.getString("fixed_category"))).list();
    }

    public List<ProductCategoryDisputeDto.Vote> findVotes(String product) {
        return jdbc.sql("""
                SELECT user_id, category_id FROM product_category_vote
                WHERE normalized_product = ? ORDER BY user_id
                """).param(product).query((rs, row) -> new ProductCategoryDisputeDto.Vote(
                rs.getLong("user_id"), rs.getString("category_id"))).list();
    }

    @Transactional
    public void fixCategory(String product, String categoryId) {
        lockVotes();
        int updated = jdbc.sql("UPDATE product_category_override SET category_id = ? WHERE normalized_product = ?")
                .params(categoryId, product).update();
        if (updated == 0) {
            jdbc.sql("INSERT INTO product_category_override (normalized_product, category_id) VALUES (?, ?)")
                    .params(product, categoryId).update();
        }
    }

    @Transactional
    public void removeOverride(String product) {
        lockVotes();
        jdbc.sql("DELETE FROM product_category_override WHERE normalized_product = ?").param(product).update();
    }

    @Transactional
    public void deleteVote(String product, long userId) {
        lockVotes();
        jdbc.sql("DELETE FROM product_category_vote WHERE normalized_product = ? AND user_id = ?")
                .params(product, userId).update();
        updateConsensus(product);
    }

    private void updateConsensus(String product) {
        List<String> leadingCategories = findLeadingCategories(product);
        if (leadingCategories.isEmpty()) {
            jdbc.sql("DELETE FROM product_category_consensus WHERE normalized_product = ?").param(product).update();
            return;
        }
        Optional<String> current = jdbc.sql(
                        "SELECT category_id FROM product_category_consensus WHERE normalized_product = ?")
                .param(product).query(String.class).optional();
        if (current.isEmpty()) {
            jdbc.sql("INSERT INTO product_category_consensus (normalized_product, category_id) VALUES (?, ?)")
                    .params(product, leadingCategories.getFirst()).update();
        } else if (!leadingCategories.contains(current.get())) {
            jdbc.sql("UPDATE product_category_consensus SET category_id = ? WHERE normalized_product = ?")
                    .params(leadingCategories.getFirst(), product).update();
        }
    }

    private void lockVotes() {
        jdbc.sql("SELECT id FROM product_category_vote_lock WHERE id = 1 FOR UPDATE").query(Integer.class).single();
    }
}
