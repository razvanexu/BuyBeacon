CREATE TABLE places_category_usage (
    usage_date DATE NOT NULL,
    category_id VARCHAR(50) NOT NULL,
    searches INTEGER NOT NULL,
    places_searches INTEGER NOT NULL,
    type_calls INTEGER NOT NULL,
    keyword_calls INTEGER NOT NULL,
    type_new_shops INTEGER NOT NULL,
    keyword_new_shops INTEGER NOT NULL,
    blocked_calls INTEGER NOT NULL,
    errors INTEGER NOT NULL,
    places_duration_ms BIGINT NOT NULL,
    CONSTRAINT places_category_usage_pkey PRIMARY KEY (usage_date, category_id),
    CONSTRAINT places_category_usage_category_id_fkey FOREIGN KEY (category_id) REFERENCES taxonomy_categories (id)
);

UPDATE category_mappings
SET places_types = ''
WHERE category_id IN ('na', 'bu', 'gc') AND places_types = 'store';
