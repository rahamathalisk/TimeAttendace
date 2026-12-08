package com.attendance.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PasswordPolicyTest {
    @Test
    void acceptsEightCharactersWithLetterAndDigit() {
        assertTrue(PasswordPolicy.isValid("abcdef12"));
        assertTrue(PasswordPolicy.isValid("  Passw0rd!  "));
    }

    @Test
    void rejectsShortOrSingleClassPasswords() {
        assertFalse(PasswordPolicy.isValid(null));
        assertFalse(PasswordPolicy.isValid("abc123"));
        assertFalse(PasswordPolicy.isValid("abcdefgh"));
        assertFalse(PasswordPolicy.isValid("12345678"));
    }
}
