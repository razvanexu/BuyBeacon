ALTER TABLE stores ADD COLUMN api_key_hash VARCHAR(64);
ALTER TABLE stores ADD COLUMN api_key_created_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE stores ADD CONSTRAINT stores_api_key_hash_key UNIQUE (api_key_hash);
ALTER TABLE stores ADD CONSTRAINT stores_api_key_check
    CHECK ((api_key_hash IS NULL AND api_key_created_at IS NULL)
        OR (api_key_hash IS NOT NULL AND api_key_created_at IS NOT NULL));
