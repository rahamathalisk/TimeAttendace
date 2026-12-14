package com.attendance.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class AuthSessionStore {
    private final JdbcTemplate jdbc;

    private final long idleTimeoutMs;

    public AuthSessionStore(JdbcTemplate jdbc, @Value("${jwt.idleTimeoutMs}") long idleTimeoutMs) {
        if (idleTimeoutMs <= 0) throw new IllegalArgumentException("Session idle timeout must be positive");
        this.jdbc = jdbc;
        this.idleTimeoutMs = idleTimeoutMs;
    }

    public long create(String id, String userId, long sessionDeadline) {
        long now = System.currentTimeMillis();
        long idleDeadline = Math.min(now + idleTimeoutMs, sessionDeadline);
        jdbc.update("DELETE FROM ta_auth_session WHERE user_id = ? AND expires_at_ms <= ?", userId, now);
        jdbc.update("INSERT INTO ta_auth_session (session_id, user_id, expires_at_ms) VALUES (?, ?, ?)", id, userId, idleDeadline);
        return idleDeadline;
    }

    // Renew only a live session and never extend it past the signed token's absolute deadline.
    public long renew(String id, String userId, long sessionDeadline) {
        long now = System.currentTimeMillis();
        if (sessionDeadline <= now) return 0;

        long idleDeadline = Math.min(now + idleTimeoutMs, sessionDeadline);
        int matched = jdbc.update("""
                UPDATE ta_auth_session
                SET expires_at_ms = LEAST(?, GREATEST(expires_at_ms, ?))
                WHERE session_id = ? AND user_id = ? AND expires_at_ms > ?
                """, sessionDeadline, idleDeadline, id, userId, now);
        // Some JDBC configurations report changed rows. A live row may already have this deadline.
        return matched > 0 || isActive(id, userId) ? idleDeadline : 0;
    }

    // Background polling may authenticate an active session, but cannot extend its idle window.
    public long currentDeadline(String id, String userId, long sessionDeadline) {
        long now = System.currentTimeMillis();
        if (sessionDeadline <= now) return 0;
        Long deadline = jdbc.queryForObject("""
                SELECT COALESCE(MAX(expires_at_ms), 0) FROM ta_auth_session
                WHERE session_id = ? AND user_id = ? AND expires_at_ms > ?
                """, Long.class, id, userId, now);
        return deadline == null ? 0 : Math.min(sessionDeadline, deadline);
    }

    public boolean isActive(String id, String userId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM ta_auth_session
                WHERE session_id = ? AND user_id = ? AND expires_at_ms > ?)
                """, Boolean.class, id, userId, System.currentTimeMillis()));
    }

    public void revoke(String id, String userId) {
        jdbc.update("DELETE FROM ta_auth_session WHERE session_id = ? AND user_id = ?", id, userId);
    }

    public void revokeAll(String userId) {
        jdbc.update("DELETE FROM ta_auth_session WHERE user_id = ?", userId);
    }
}
