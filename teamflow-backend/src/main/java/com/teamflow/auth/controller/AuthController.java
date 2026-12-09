package com.teamflow.auth.controller;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.teamflow.auth.config.TeamflowSecurityProperties;
import com.teamflow.auth.dto.AccessTokenResponse;
import com.teamflow.auth.dto.LoginRequest;
import com.teamflow.auth.dto.RegisterRequest;
import com.teamflow.auth.exception.InvalidRefreshTokenException;
import com.teamflow.auth.service.AuthService;
import com.teamflow.auth.service.LoginResult;
import com.teamflow.user.dto.UserResponse;

import jakarta.validation.Valid;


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

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest request) {
        return UserResponse.from(authService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AccessTokenResponse> login(@Valid @RequestBody LoginRequest request) {
        return tokenResponse(authService.login(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AccessTokenResponse> refresh(
            @CookieValue(name = RefreshCookieFactory.COOKIE_NAME, required = false) String refreshToken) {
        return tokenResponse(authService.refresh(refreshToken));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(name = RefreshCookieFactory.COOKIE_NAME, required = false) String refreshToken) {
        authService.logout(refreshToken);
        return ResponseEntity.noContent()   // 204 : succès, pas de corps
                .header(HttpHeaders.SET_COOKIE, cookieFactory.clear().toString())   // Max-Age=0 : le navigateur supprime le cookie
                .build();
    }

    /**
     * Refresh token refusé : 401, et on supprime le cookie (inutile que le navigateur le
     * renvoie à chaque requête). Même réponse quelle que soit la cause.
     *
     * Ce @ExceptionHandler est local à CE contrôleur (et non dans le GlobalExceptionHandler)
     * parce qu'il a besoin du cookieFactory pour ajouter l'en-tête Set-Cookie.
     */
    @ExceptionHandler(InvalidRefreshTokenException.class)
    ResponseEntity<ProblemDetail> handleInvalidRefreshToken(InvalidRefreshTokenException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, exception.getMessage());
        problem.setTitle("Invalid refresh token");
        problem.setProperty("code", "INVALID_REFRESH_TOKEN");
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.SET_COOKIE, cookieFactory.clear().toString())
                .body(problem);
    }


    private ResponseEntity<AccessTokenResponse> tokenResponse(LoginResult result) {
        AccessTokenResponse body = new AccessTokenResponse(
                result.accessToken().value(), "Bearer", properties.accessTokenTtl().toSeconds());

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookieFactory.create(result.refreshToken().value()).toString())
                .body(body);
    }
}