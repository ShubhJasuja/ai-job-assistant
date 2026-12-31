package com.jobassistant.security;

import com.jobassistant.entity.User;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.nio.charset.StandardCharsets;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenPurposeTest {
    @Test
    void acceptsOnlyBoundedUncompressedSignedTokens() {
        String secret = "test-only-signing-key-with-at-least-32-characters";
        JwtService service = new JwtService();
        ReflectionTestUtils.setField(service, "secretKey", secret);
        var signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        String compressed = Jwts.builder().subject("tester@example.test")
                .compressWith(Jwts.ZIP.DEF).signWith(signingKey).compact();

        assertThatThrownBy(() -> service.extractUsername(compressed)).isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> service.extractUsername("a.b.c.d.e")).isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> service.extractUsername("a." + "b".repeat(8192) + ".c"))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void refreshTokenCannotAuthenticateAsAnAccessToken() {
        JwtService service = new JwtService();
        ReflectionTestUtils.setField(service, "secretKey", "test-only-signing-key-with-at-least-32-characters");
        ReflectionTestUtils.setField(service, "jwtExpiration", 900000L);
        ReflectionTestUtils.setField(service, "refreshTokenExpiration", 604800000L);
        User user = User.builder().id(1L).email("tester@example.test").build();
        var details = org.springframework.security.core.userdetails.User
                .withUsername(user.getEmail()).password("unused").authorities("USER").build();
        assertThat(service.isTokenValid(service.generateAccessToken(user), details)).isTrue();
        assertThat(service.isTokenValid(service.generateRefreshToken(user), details)).isFalse();
    }
}
