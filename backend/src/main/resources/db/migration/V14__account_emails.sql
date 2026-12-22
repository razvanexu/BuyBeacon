INSERT INTO app_settings (setting_key, setting_value) VALUES ('account.emails-enabled', 'false');

CREATE TABLE pending_registrations (
    email VARCHAR(255) PRIMARY KEY,
    password_hash VARCHAR(255) NOT NULL,
    code_hash VARCHAR(255) NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0,
    expires_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    sent_at TIMESTAMP(6) WITH TIME ZONE NOT NULL
);

CREATE TABLE account_codes (
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    purpose VARCHAR(30) NOT NULL CHECK (purpose IN ('RESET', 'CHANGE_PASSWORD')),
    token_version INTEGER NOT NULL,
    password_hash VARCHAR(255),
    code_hash VARCHAR(255) NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0,
    expires_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    sent_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    PRIMARY KEY (user_id, purpose)
);

CREATE INDEX pending_registrations_expiry_idx ON pending_registrations(expires_at);
CREATE INDEX account_codes_expiry_idx ON account_codes(expires_at);

CREATE TABLE account_email_requests (
    email_key VARCHAR(64) NOT NULL,
    requested_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    PRIMARY KEY (email_key, requested_at)
);

CREATE INDEX account_email_requests_time_idx ON account_email_requests(requested_at);
