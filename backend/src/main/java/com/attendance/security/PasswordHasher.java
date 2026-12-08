package com.attendance.security;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Hashes new passwords with bcrypt and still verifies the legacy salted SHA-256 hashes
 * so existing accounts keep working until they are upgraded on their next sign-in.
 */
@Component
public class PasswordHasher {
    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder(12);
    private final LegacyPasswordEncoder legacy;

    public PasswordHasher(LegacyPasswordEncoder legacy) {
        this.legacy = legacy;
    }

    public String hash(String rawPassword) {
        return bcrypt.encode(rawPassword);
    }

    public boolean matches(String rawPassword, String storedHash, String userId) {
        if (rawPassword == null || storedHash == null) return false;
        if (isBcrypt(storedHash)) {
            return bcrypt.matches(rawPassword, storedHash);
        }
        return legacy.matchesWithSalt(rawPassword, storedHash, userId);
    }

    /** True when the stored value is still a legacy hash that should be replaced after a successful check. */
    public boolean needsUpgrade(String storedHash) {
        return storedHash != null && !isBcrypt(storedHash);
    }

    private static boolean isBcrypt(String hash) {
        return hash.startsWith("$2a$") || hash.startsWith("$2b$") || hash.startsWith("$2y$");
    }
}
