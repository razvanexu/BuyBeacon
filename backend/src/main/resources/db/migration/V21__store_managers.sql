ALTER TABLE company_accounts DROP CONSTRAINT company_accounts_company_key;
ALTER TABLE company_accounts ALTER COLUMN password_hash DROP NOT NULL;
ALTER TABLE company_accounts ADD COLUMN role VARCHAR(20) DEFAULT 'ADMIN' NOT NULL;
ALTER TABLE company_accounts ALTER COLUMN role DROP DEFAULT;
ALTER TABLE company_accounts ADD COLUMN name VARCHAR(100);
ALTER TABLE company_accounts ADD COLUMN phone VARCHAR(30);
ALTER TABLE company_accounts ADD COLUMN enabled BOOLEAN DEFAULT TRUE NOT NULL;
ALTER TABLE company_accounts ADD CONSTRAINT company_accounts_role_check CHECK (role IN ('ADMIN', 'MANAGER'));
ALTER TABLE company_accounts ADD CONSTRAINT company_accounts_manager_name_check CHECK (role <> 'MANAGER' OR name IS NOT NULL);
CREATE INDEX idx_company_accounts_company ON company_accounts (company_id);

ALTER TABLE stores ADD COLUMN manager_id BIGINT;
ALTER TABLE stores ADD CONSTRAINT stores_manager_id_fkey
    FOREIGN KEY (manager_id) REFERENCES company_accounts (id) ON DELETE SET NULL;
CREATE INDEX idx_stores_manager ON stores (manager_id);

CREATE TABLE company_password_links (
    token_hash VARCHAR(64) NOT NULL,
    account_id BIGINT NOT NULL,
    expires_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT company_password_links_pkey PRIMARY KEY (token_hash),
    CONSTRAINT company_password_links_account_id_fkey
        FOREIGN KEY (account_id) REFERENCES company_accounts (id) ON DELETE CASCADE
);
CREATE INDEX idx_company_password_links_account ON company_password_links (account_id);
CREATE INDEX idx_company_password_links_expiry ON company_password_links (expires_at);
