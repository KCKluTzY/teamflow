package com.teamflow.auth.service;

public record LoginResult( JwtService.AccessToken accessToken, RefreshTokenService.IssuedRefreshToken refreshToken) {
    
}
