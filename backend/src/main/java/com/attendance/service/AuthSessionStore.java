package com.attendance.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class AuthSessionStore {
    private final JdbcTemplate jdbc;

    public AuthSessionStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void create(String id, String userId, long expiresAt) {
        jdbc.update("DELETE FROM ta_auth_session WHERE user_id = ? AND expires_at_ms <= ?", userId, System.currentTimeMillis());
        jdbc.update("INSERT INTO ta_auth_session (session_id, user_id, expires_at_ms) VALUES (?, ?, ?)", id, userId, expiresAt);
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
