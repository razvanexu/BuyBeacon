package com.buybeacon.backend.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

@Repository
public class CompanyPasswordLinkRepository {

    private final JdbcClient jdbc;

    public CompanyPasswordLinkRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void save(String tokenHash, long accountId, Instant expiresAt) {
        jdbc.sql("INSERT INTO company_password_links (token_hash, account_id, expires_at) VALUES (?, ?, ?)")
                .params(tokenHash, accountId, timestamp(expiresAt)).update();
    }

    public Optional<Long> findAccountId(String tokenHash, Instant now) {
        return jdbc.sql("SELECT account_id FROM company_password_links WHERE token_hash = ? AND expires_at > ?")
                .params(tokenHash, timestamp(now)).query(Long.class).optional();
    }

    public boolean delete(String tokenHash) {
        return jdbc.sql("DELETE FROM company_password_links WHERE token_hash = ?").param(tokenHash).update() > 0;
    }

    public void deleteAll(long accountId) {
        jdbc.sql("DELETE FROM company_password_links WHERE account_id = ?").param(accountId).update();
    }

    public void deleteExpired(Instant now) {
        jdbc.sql("DELETE FROM company_password_links WHERE expires_at <= ?").param(timestamp(now)).update();
    }

    private static OffsetDateTime timestamp(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
