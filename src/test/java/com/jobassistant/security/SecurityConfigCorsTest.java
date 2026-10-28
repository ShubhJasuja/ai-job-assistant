package com.jobassistant.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import static org.junit.jupiter.api.Assertions.*;

class SecurityConfigCorsTest {

    @Test
    void allowsConfiguredOriginsWithoutCredentialedWildcardAccess() {
        SecurityConfig securityConfig = new SecurityConfig(
                "http://localhost:5173, https://pathwise.example.com");
        UrlBasedCorsConfigurationSource source = securityConfig.corsConfigurationSource();
        CorsConfiguration configuration = source.getCorsConfiguration(
                new MockHttpServletRequest("OPTIONS", "/api/v1/jobs"));

        assertNotNull(configuration);
        assertEquals("http://localhost:5173",
                configuration.checkOrigin("http://localhost:5173"));
        assertEquals("https://pathwise.example.com",
                configuration.checkOrigin("https://pathwise.example.com"));
        assertNull(configuration.checkOrigin("https://untrusted.example"));
        assertTrue(Boolean.TRUE.equals(configuration.getAllowCredentials()));
        configuration.validateAllowCredentials();
        CorsConfiguration wildcard=new SecurityConfig("*").corsConfigurationSource().getCorsConfiguration(new MockHttpServletRequest("OPTIONS","/api/v1/auth/refresh"));
        assertThrows(IllegalArgumentException.class,wildcard::validateAllowCredentials);
        assertTrue(configuration.getAllowedMethods().contains("GET"));
        assertTrue(configuration.getAllowedHeaders().contains("Authorization"));
    }
}
