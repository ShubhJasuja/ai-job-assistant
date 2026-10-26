package com.jobassistant.security;

import com.jobassistant.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import static org.assertj.core.api.Assertions.assertThat;

class JwtTokenPurposeTest {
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
