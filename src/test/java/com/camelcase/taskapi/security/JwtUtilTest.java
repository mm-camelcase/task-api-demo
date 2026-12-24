package com.camelcase.taskapi.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SignatureException;
import io.jsonwebtoken.security.WeakKeyException;

class JwtUtilTest {

    // Random for each run. No secret is stored in the repository.
    private static String randomSecret() {
        return UUID.randomUUID() + "-" + UUID.randomUUID();
    }

    @Test
    void tokenCarriesTheUsername() {
        JwtUtil jwtUtil = new JwtUtil(randomSecret());

        String token = jwtUtil.generateToken("admin");

        assertThat(jwtUtil.getUsername(token)).isEqualTo("admin");
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        String token = new JwtUtil(randomSecret()).generateToken("admin");

        assertThatThrownBy(() -> new JwtUtil(randomSecret()).getUsername(token))
                .isInstanceOf(SignatureException.class);
    }

    @Test
    void secretIsReadAsUtf8() {
        String secret = "ключ-señal-" + randomSecret();
        String token = new JwtUtil(secret).generateToken("admin");

        String subject = Jwts.parser()
                .verifyWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8)))
                .build()
                .parseSignedClaims(token)
                .getPayload()
                .getSubject();

        assertThat(subject).isEqualTo("admin");
    }

    @Test
    void secretShorterThan32BytesFailsAtStartup() {
        assertThatThrownBy(() -> new JwtUtil("too-short"))
                .isInstanceOf(WeakKeyException.class);
    }

    @Test
    void emptySecretGetsARandomKeyForThisRunOnly() {
        JwtUtil first = new JwtUtil("");
        JwtUtil second = new JwtUtil("");

        String token = first.generateToken("admin");

        assertThat(first.getUsername(token)).isEqualTo("admin");
        assertThatThrownBy(() -> second.getUsername(token))
                .isInstanceOf(SignatureException.class);
    }
}
