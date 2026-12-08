package com.attendance.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PasswordHasherTest {
    private final LegacyPasswordEncoder legacy = new LegacyPasswordEncoder();
    private final PasswordHasher hasher = new PasswordHasher(legacy);

    @Test
    void newHashesUseBcryptAndVerify() {
        String hash = hasher.hash("S3cret!pw");
        assertTrue(hash.startsWith("$2"));
        assertTrue(hash.length() <= 120);
        assertTrue(hasher.matches("S3cret!pw", hash, "user1"));
        assertFalse(hasher.matches("wrong", hash, "user1"));
        assertFalse(hasher.needsUpgrade(hash));
    }

    @Test
    void legacySha256HashesStillVerifyAndAreFlaggedForUpgrade() {
        String old = legacy.encodeWithSalt("oldpass", "user1");
        assertTrue(hasher.matches("oldpass", old, "user1"));
        assertFalse(hasher.matches("oldpass", old, "other-user"));
        assertFalse(hasher.matches("nope", old, "user1"));
        assertTrue(hasher.needsUpgrade(old));
    }

    @Test
    void nullInputsNeverMatch() {
        assertFalse(hasher.matches(null, "x", "u"));
        assertFalse(hasher.matches("x", null, "u"));
    }
}
