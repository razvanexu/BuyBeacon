UPDATE category_mappings
SET osm_tags = REPLACE(osm_tags, ',shop=general', '')
WHERE (category_id = 'fb' OR category_id LIKE 'fb-%')
  AND osm_tags LIKE '%,shop=general';
