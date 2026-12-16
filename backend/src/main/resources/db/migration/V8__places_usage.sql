CREATE TABLE external_api_usage (
    api VARCHAR(50) NOT NULL,
    usage_date DATE NOT NULL,
    calls INTEGER NOT NULL,
    CONSTRAINT external_api_usage_pkey PRIMARY KEY (api, usage_date)
);

INSERT INTO app_settings (setting_key, setting_value) VALUES
    ('places.enabled', 'true'),
    ('places.min-osm-shops', '5'),
    ('places.daily-cap', '150');
