package com.teamflow.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.teamflow.auth.config.TeamflowSecurityProperties;
import com.teamflow.auth.entity.RefreshToken;
import com.teamflow.auth.repository.RefreshTokenRepository;
import com.teamflow.user.entity.User;

@Service
public class RefreshTokenService {
    public record IssuedRefreshToken(String value, Instant expiresAt) {
    }

    private static final int TOKEN_BYTES = 32;

    private final SecureRandom secureRandom = new SecureRandom();

    private final RefreshTokenRepository refreshTokens;
    private final TeamflowSecurityProperties properties;
    private final Clock clock;

    public RefreshTokenService(RefreshTokenRepository refreshTokens, TeamflowSecurityProperties properties, Clock clock){

        this.refreshTokens = refreshTokens;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional public IssuedRefreshToken startNewFamily(User user) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(properties.refreshTokenTtl());
        String value = generateValue();

        refreshTokens.save(new RefreshToken(user, hash(value), UUID.randomUUID(), now, expiresAt));
        return new IssuedRefreshToken(value, expiresAt);
    }

    private String generateValue() {
        byte[] bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String hash(String tokenValue) {
        try{
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(tokenValue.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }

}
