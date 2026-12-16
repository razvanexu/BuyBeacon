UPDATE product_category_submission
SET category_id = 'fb-2-1-3'
WHERE normalized_product = 'paine' AND category_id = 'fb';

UPDATE category_mappings
SET places_types = 'supermarket,grocery_store,convenience_store'
WHERE category_id IN ('fb-1-3', 'fb-1-14', 'fb-2-3', 'fb-2-6', 'fb-2-10', 'fb-2-12')
  AND places_types = 'supermarket';

UPDATE category_mappings
SET places_types = 'liquor_store,supermarket,grocery_store,convenience_store'
WHERE category_id = 'fb-1-1' AND places_types = 'liquor_store,supermarket';

UPDATE category_mappings
SET places_types = 'bakery,supermarket,grocery_store,convenience_store'
WHERE category_id = 'fb-2-1' AND places_types = 'bakery,supermarket';
