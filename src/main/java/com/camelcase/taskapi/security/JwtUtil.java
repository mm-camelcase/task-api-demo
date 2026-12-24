package com.camelcase.taskapi.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

import javax.crypto.SecretKey;

@Component
public class JwtUtil {

    private static final Logger logger = LoggerFactory.getLogger(JwtUtil.class);

    private final SecretKey key;

    /**
     * @param secret the signing secret, from the JWT_SECRET environment variable. It must be at
     *               least 32 bytes or startup fails. If it is empty, a random key is made for this
     *               run, so no secret has to be stored in the repository.
     */
    public JwtUtil(@Value("${jwt.secret:}") String secret) {
        if (secret == null || secret.isBlank()) {
            logger.warn("JWT_SECRET is not set. Using a random signing key for this run. "
                    + "Tokens stop working when the app restarts.");
            this.key = Jwts.SIG.HS256.key().build();
        } else {
            this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        }
    }

    public String generateToken(String username) {
        return Jwts.builder()
                .claim("sub", username)
                .issuedAt(new Date())
                .expiration(Date.from(Instant.now().plus(1, ChronoUnit.HOURS))) // 1 hour expiry
                .signWith(key)
                .compact();
    }

    public String getUsername(String token) {
        return Jwts.parser()
            .verifyWith(key)
            .build().parseSignedClaims(token)
            .getPayload()
            .getSubject();
    }
}
