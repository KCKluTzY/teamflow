package com.teamflow.auth.controller;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.teamflow.auth.config.TeamflowSecurityProperties;
import com.teamflow.auth.dto.AccessTokenResponse;
import com.teamflow.auth.dto.LoginRequest;
import com.teamflow.auth.dto.RegisterRequest;
import com.teamflow.auth.service.AuthService;
import com.teamflow.auth.service.LoginResult;
import com.teamflow.user.dto.UserResponse;

import jakarta.validation.Valid;

 // Points d'entrée HTTP de l'authentification.

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final RefreshCookieFactory cookieFactory;
    private final TeamflowSecurityProperties properties;

    public AuthController(AuthService authService, RefreshCookieFactory cookieFactory,
            TeamflowSecurityProperties properties) {
        this.authService = authService;
        this.cookieFactory = cookieFactory;
        this.properties = properties;
    }

    /** Crée un compte : renvoie 201 et le profil créé (sans mot de passe). */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest request) {
        return UserResponse.from(authService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AccessTokenResponse> login(@Valid @RequestBody LoginRequest request) {
        LoginResult result = authService.login(request);

        AccessTokenResponse body = new AccessTokenResponse(
                result.accessToken().value(), "Bearer", properties.accessTokenTtl().toSeconds());

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookieFactory.create(result.refreshToken().value()).toString())
                .body(body);
    }
}