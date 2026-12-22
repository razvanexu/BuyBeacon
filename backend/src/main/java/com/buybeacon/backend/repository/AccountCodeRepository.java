package com.buybeacon.backend.repository;

import com.buybeacon.backend.model.AccountCodePurpose;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

@Repository
public class AccountCodeRepository {

    private final JdbcTemplate jdbc;

    public AccountCodeRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Code(String hash, int attempts, Instant expiresAt, Instant sentAt) {}

    public record PendingRegistration(String passwordHash, Code code) {}

    public record AccountCode(String passwordHash, int tokenVersion, Code code) {}

    public Optional<PendingRegistration> pending(String email, boolean lock) {
        return jdbc.query("SELECT * FROM pending_registrations WHERE email = ?" + (lock ? " FOR UPDATE" : ""),
                (rs, row) -> new PendingRegistration(rs.getString("password_hash"), readCode(rs)), email)
                .stream().findFirst();
    }

    public void savePending(String email, String passwordHash, Code code) {
        int updated = jdbc.update("""
                UPDATE pending_registrations SET password_hash = ?, code_hash = ?, attempts = 0, expires_at = ?, sent_at = ?
                WHERE email = ?
                """, passwordHash, code.hash(), timestamp(code.expiresAt()), timestamp(code.sentAt()), email);
        if (updated == 0) {
            jdbc.update("""
                    INSERT INTO pending_registrations (email, password_hash, code_hash, expires_at, sent_at)
                    VALUES (?, ?, ?, ?, ?)
                    """, email, passwordHash, code.hash(), timestamp(code.expiresAt()), timestamp(code.sentAt()));
        }
    }

    public void failPending(String email) {
        jdbc.update("UPDATE pending_registrations SET attempts = attempts + 1 WHERE email = ?", email);
    }

    public void deletePending(String email) {
        jdbc.update("DELETE FROM pending_registrations WHERE email = ?", email);
    }

    public Optional<AccountCode> accountCode(long userId, AccountCodePurpose purpose) {
        return jdbc.query("SELECT * FROM account_codes WHERE user_id = ? AND purpose = ? FOR UPDATE",
                (rs, row) -> new AccountCode(rs.getString("password_hash"), rs.getInt("token_version"), readCode(rs)),
                userId, purpose.name()).stream().findFirst();
    }

    public void saveAccountCode(long userId, AccountCodePurpose purpose, int tokenVersion, String passwordHash, Code code) {
        int updated = jdbc.update("""
                UPDATE account_codes SET token_version = ?, password_hash = ?, code_hash = ?, attempts = 0,
                    expires_at = ?, sent_at = ? WHERE user_id = ? AND purpose = ?
                """, tokenVersion, passwordHash, code.hash(), timestamp(code.expiresAt()), timestamp(code.sentAt()),
                userId, purpose.name());
        if (updated == 0) {
            jdbc.update("""
                    INSERT INTO account_codes (user_id, purpose, token_version, password_hash, code_hash, expires_at, sent_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, userId, purpose.name(), tokenVersion, passwordHash, code.hash(),
                    timestamp(code.expiresAt()), timestamp(code.sentAt()));
        }
    }

    public void failAccountCode(long userId, AccountCodePurpose purpose) {
        jdbc.update("UPDATE account_codes SET attempts = attempts + 1 WHERE user_id = ? AND purpose = ?",
                userId, purpose.name());
    }

    public void deleteAccountCodes(long userId) {
        jdbc.update("DELETE FROM account_codes WHERE user_id = ?", userId);
    }

    public void deleteExpired(Instant now) {
        jdbc.update("DELETE FROM pending_registrations WHERE expires_at <= ?", timestamp(now));
        jdbc.update("DELETE FROM account_codes WHERE expires_at <= ?", timestamp(now));
        jdbc.update("DELETE FROM account_email_requests WHERE requested_at <= ?", timestamp(now.minus(Duration.ofHours(1))));
    }

    public boolean recordRequest(String emailKey, Instant now) {
        var recentRequests = jdbc.query("""
                SELECT requested_at FROM account_email_requests
                WHERE email_key = ? AND requested_at > ? ORDER BY requested_at DESC
                """, (rs, row) -> rs.getObject("requested_at", OffsetDateTime.class).toInstant(),
                emailKey, timestamp(now.minus(Duration.ofHours(1))));
        if (recentRequests.size() >= 5 ||
                (!recentRequests.isEmpty() && now.isBefore(recentRequests.getFirst().plus(Duration.ofMinutes(1))))) {
            return false;
        }
        jdbc.update("INSERT INTO account_email_requests (email_key, requested_at) VALUES (?, ?)",
                emailKey, timestamp(now));
        return true;
    }

    private static Code readCode(ResultSet rs) throws SQLException {
        return new Code(rs.getString("code_hash"), rs.getInt("attempts"),
                rs.getObject("expires_at", OffsetDateTime.class).toInstant(),
                rs.getObject("sent_at", OffsetDateTime.class).toInstant());
    }

    private static OffsetDateTime timestamp(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
