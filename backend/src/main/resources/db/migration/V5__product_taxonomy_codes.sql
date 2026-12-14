ALTER TABLE product_category_submission RENAME COLUMN places_type TO category_id;

UPDATE product_category_submission SET category_id = CASE category_id
    WHEN 'supermarket' THEN 'fb'
    WHEN 'hardware_store' THEN 'ha'
    WHEN 'pharmacy' THEN 'hb-1-16'
    WHEN 'electronics_store' THEN 'el'
    WHEN 'clothing_store' THEN 'aa'
    WHEN 'pet_store' THEN 'ap'
    WHEN 'book_store' THEN 'me-1'
    ELSE 'na'
END;

ALTER TABLE product_category_submission ALTER COLUMN category_id SET DATA TYPE VARCHAR(50);

ALTER TABLE product_category_submission
    ADD CONSTRAINT product_category_submission_category_id_fkey
    FOREIGN KEY (category_id) REFERENCES taxonomy_categories (id);
