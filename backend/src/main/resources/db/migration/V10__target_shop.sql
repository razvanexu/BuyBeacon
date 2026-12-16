ALTER TABLE shopping_list_items ADD COLUMN target_shop_id VARCHAR(100);
ALTER TABLE shopping_list_items ADD COLUMN target_shop_name VARCHAR(255);
ALTER TABLE shopping_list_items ADD COLUMN target_shop_latitude DOUBLE PRECISION;
ALTER TABLE shopping_list_items ADD COLUMN target_shop_longitude DOUBLE PRECISION;

ALTER TABLE shopping_list_items ADD CONSTRAINT shopping_list_items_target_shop_check CHECK (
    (target_shop_id IS NULL AND target_shop_name IS NULL
        AND target_shop_latitude IS NULL AND target_shop_longitude IS NULL)
    OR (target_shop_id IS NOT NULL AND target_shop_name IS NOT NULL
        AND target_shop_latitude IS NOT NULL AND target_shop_longitude IS NOT NULL)
);

CREATE INDEX idx_cached_shops_source_id ON cached_shops (source_id);
