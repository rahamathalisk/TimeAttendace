package com.attendance.security;

/** Minimum rules for new passwords: 8+ characters with at least one letter and one digit. */
public final class PasswordPolicy {
    public static final String MESSAGE = "Password must be at least 8 characters and include a letter and a number.";

    private PasswordPolicy() {}

    public static boolean isValid(String password) {
        if (password == null || password.trim().length() < 8) return false;
        boolean letter = false;
        boolean digit = false;
        for (char c : password.trim().toCharArray()) {
            if (Character.isLetter(c)) letter = true;
            else if (Character.isDigit(c)) digit = true;
        }
        return letter && digit;
    }
}
