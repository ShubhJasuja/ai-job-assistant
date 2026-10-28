package com.jobassistant.dto;

/**
 * DTO for authentication response.
 * Service grant. Controllers move the refresh credential into an HttpOnly cookie;
 * public JSON contains only the short-lived access token.
 */
public class AuthResponse {

    private String accessToken;
    private String refreshToken;

    public AuthResponse() {}

    public AuthResponse(String accessToken, String refreshToken) {
        this.accessToken = accessToken;
        this.refreshToken = refreshToken;
    }

    public String getAccessToken() { return accessToken; }
    public void setAccessToken(String accessToken) { this.accessToken = accessToken; }
    public String getRefreshToken() { return refreshToken; }
    public void setRefreshToken(String refreshToken) { this.refreshToken = refreshToken; }
}
