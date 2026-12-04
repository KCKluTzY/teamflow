package com.teamflow.auth.controller;

import java.time.Duration;

import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import com.teamflow.auth.config.TeamflowSecurityProperties;


@Component 
public class RefreshCookieFactory {
    
    static final String COOKIE_NAME = "refresh_token";
    private static final String COOKIE_PATH = "/api/auth";

    private final TeamflowSecurityProperties properties;

    RefreshCookieFactory(TeamflowSecurityProperties properties) {
        this.properties = properties;
    }

    ResponseCookie create(String tokenValue) {
        return build(tokenValue, properties.refreshTokenTtl());
    }

    ResponseCookie clear() {
        return build("", Duration.ZERO);
    }

    private ResponseCookie build(String value, Duration maxAge) {
        return ResponseCookie.from(COOKIE_NAME, value)
                .httpOnly(true)
                .secure(properties.cookieSecure())
                .sameSite("Strict")
                .path(COOKIE_PATH)
                .maxAge(maxAge)
                .build();
    }
}
