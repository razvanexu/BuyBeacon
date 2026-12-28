CREATE TABLE product_category_vote (
    normalized_product VARCHAR(255) NOT NULL,
    user_id BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    category_id VARCHAR(50) NOT NULL REFERENCES taxonomy_categories (id),
    submitted_at TIMESTAMP(6) WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (normalized_product, user_id)
);

CREATE INDEX idx_product_category_vote_user ON product_category_vote (user_id);

CREATE TABLE product_category_override (
    normalized_product VARCHAR(255) PRIMARY KEY,
    category_id VARCHAR(50) NOT NULL REFERENCES taxonomy_categories (id)
);

CREATE TABLE product_category_consensus (
    normalized_product VARCHAR(255) PRIMARY KEY,
    category_id VARCHAR(50) NOT NULL REFERENCES taxonomy_categories (id)
);

CREATE TABLE product_category_vote_lock (
    id INTEGER PRIMARY KEY
);

INSERT INTO product_category_vote_lock (id) VALUES (1);
