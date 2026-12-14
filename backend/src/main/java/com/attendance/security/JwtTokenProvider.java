package com.attendance.security;

import io.jsonwebtoken.*;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.UUID;

@Component
public class JwtTokenProvider {

    @Value("${jwt.secret}")
    private String jwtSecret;

    @Value("${jwt.expirationMs}")
    private long jwtExpirationMs;

    private SecretKey getSigningKey() {
        byte[] keyBytes = Decoders.BASE64.decode(jwtSecret);
        return Keys.hmacShaKeyFor(keyBytes);
    }

    public record IssuedToken(String value, String sessionId, long expiresAtMs) {}

    public IssuedToken generateToken(String userId, String empNo, String name, Integer role) {
        Date now = new Date();
        Date expiryDate = new Date((now.getTime() / 1000) * 1000 + jwtExpirationMs);

        String sessionId = UUID.randomUUID().toString();
        String token = Jwts.builder()
                .subject(userId)
                .id(sessionId)
                .claim("empNo", empNo)
                .claim("name", name)
                .claim("role", role)
                .claim("idleSession", true)
                .issuedAt(now)
                .expiration(expiryDate)
                .signWith(getSigningKey(), Jwts.SIG.HS256)
                .compact();
        return new IssuedToken(token, sessionId, expiryDate.getTime());
    }

    public long sessionDeadline(Claims claims) {
        return Math.min(claims.getExpiration().getTime(), claims.getIssuedAt().getTime() + jwtExpirationMs);
    }

    public Claims getClaimsFromToken(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

}
