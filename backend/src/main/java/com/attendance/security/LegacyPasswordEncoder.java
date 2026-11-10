package com.attendance.security;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Password encoder supporting legacy SHA-256 with salt:
 * SHA-256(rawPassword + "{" + salt + "}")
 * where salt is typically the userId.
 */
@Component
public class LegacyPasswordEncoder implements PasswordEncoder {

    public String encodeWithSalt(String rawPassword, String salt) {
        if (rawPassword == null) {
            return null;
        }
        try {
            String salted = rawPassword + "{" + (salt != null ? salt : "") + "}";
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(salted.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 algorithm not available", e);
        }
    }

    public boolean matchesWithSalt(String rawPassword, String encodedPassword, String salt) {
        if (encodedPassword == null || rawPassword == null) {
            return false;
        }
        String computed = encodeWithSalt(rawPassword, salt);
        return encodedPassword.equalsIgnoreCase(computed);
    }

    @Override
    public String encode(CharSequence rawPassword) {
        return encodeWithSalt(rawPassword.toString(), "");
    }

    @Override
    public boolean matches(CharSequence rawPassword, String encodedPassword) {
        return matchesWithSalt(rawPassword.toString(), encodedPassword, "");
    }
}
