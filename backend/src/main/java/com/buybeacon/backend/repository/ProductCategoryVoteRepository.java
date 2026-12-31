package com.buybeacon.backend.repository;

import com.buybeacon.backend.dto.CategorySuggestionDto;
import com.buybeacon.backend.dto.ProductCategoryDisputeDto;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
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
        Map<String, List<ProductCategoryDisputeDto.Choice>> choices = new HashMap<>();
        List<ProductCategoryDisputeDto> disputes = jdbc.sql("""
                SELECT d.product, o.category_id IS NOT NULL AS is_fixed,
                       c.id AS category_id, c.name_ro AS category_name, parent.name_ro AS parent_name
                FROM (
                    SELECT normalized_product AS product FROM product_category_vote
                    GROUP BY normalized_product HAVING COUNT(DISTINCT category_id) > 1
                    UNION
                    SELECT normalized_product FROM product_category_override
                ) d
                LEFT JOIN product_category_override o ON o.normalized_product = d.product
                LEFT JOIN product_category_consensus s ON s.normalized_product = d.product
                JOIN taxonomy_categories c ON c.id = COALESCE(o.category_id, s.category_id)
                LEFT JOIN taxonomy_categories parent ON parent.id = c.parent_id
                LEFT JOIN (
                    SELECT normalized_product, COUNT(*) AS votes FROM product_category_vote
                    GROUP BY normalized_product
                ) v ON v.normalized_product = d.product
                ORDER BY is_fixed, COALESCE(v.votes, 0) DESC, d.product LIMIT ? OFFSET ?
                """).params(limit, offset).query((rs, row) -> {
            String product = rs.getString("product");
            return new ProductCategoryDisputeDto(product, toCategory(rs), rs.getBoolean("is_fixed"),
                    choices.computeIfAbsent(product, any -> new ArrayList<>()));
        }).list();
        if (!disputes.isEmpty()) {
            readChoices(choices);
        }
        return disputes;
    }

    private void readChoices(Map<String, List<ProductCategoryDisputeDto.Choice>> choices) {
        jdbc.sql("""
                SELECT v.normalized_product, COUNT(*) AS votes,
                       c.id AS category_id, c.name_ro AS category_name, parent.name_ro AS parent_name
                FROM product_category_vote v
                JOIN taxonomy_categories c ON c.id = v.category_id
                LEFT JOIN taxonomy_categories parent ON parent.id = c.parent_id
                WHERE v.normalized_product IN (:products)
                GROUP BY v.normalized_product, c.id, c.name_ro, parent.name_ro
                ORDER BY COUNT(*) DESC, MIN(v.submitted_at), c.id
                """).param("products", List.copyOf(choices.keySet())).query(rs -> {
            choices.get(rs.getString("normalized_product"))
                    .add(new ProductCategoryDisputeDto.Choice(toCategory(rs), rs.getLong("votes")));
        });
    }

    private static CategorySuggestionDto toCategory(ResultSet row) throws SQLException {
        return new CategorySuggestionDto(
                row.getString("category_id"), row.getString("category_name"), row.getString("parent_name"));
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
