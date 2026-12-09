package com.teamflow.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.teamflow.auth.config.TeamflowSecurityProperties;
import com.teamflow.auth.entity.RefreshToken;
import com.teamflow.auth.exception.InvalidRefreshTokenException;
import com.teamflow.auth.repository.RefreshTokenQueries;
import com.teamflow.auth.repository.RefreshTokenQueries.RotatedToken;
import com.teamflow.auth.repository.RefreshTokenQueries.TokenState;
import com.teamflow.auth.repository.RefreshTokenRepository;
import com.teamflow.user.entity.User;
import com.teamflow.user.repository.UserRepository;

@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);

    public record IssuedRefreshToken(String value, Instant expiresAt) {
    }

    public record RotationResult(UUID userId, IssuedRefreshToken refreshToken) {
    }

    private static final int TOKEN_BYTES = 32;

    private final SecureRandom secureRandom = new SecureRandom();

    private final RefreshTokenRepository refreshTokens;
    private final RefreshTokenQueries queries;
    private final UserRepository users;
    private final TeamflowSecurityProperties properties;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public RefreshTokenService(RefreshTokenRepository refreshTokens, RefreshTokenQueries queries,
            UserRepository users, TeamflowSecurityProperties properties, Clock clock,
            PlatformTransactionManager transactionManager) {

        this.refreshTokens = refreshTokens;
        this.queries = queries;
        this.users = users;
        this.properties = properties;
        this.clock = clock;

        this.transaction = new TransactionTemplate(transactionManager);
    }


    @Transactional
    public IssuedRefreshToken startNewFamily(User user) {
        return issue(user, UUID.randomUUID(), clock.instant());
    }

    public RotationResult rotate(String presentedValue) {
        if (presentedValue == null || presentedValue.isBlank()) {
            throw new InvalidRefreshTokenException();
        }
        String presentedHash = hash(presentedValue);

        RotationResult rotated = transaction.execute(status -> rotateInTransaction(presentedHash));
        if (rotated != null) {
            return rotated;
        }

        handleRejectedToken(presentedHash);
        throw new InvalidRefreshTokenException();
    }

    /**
     * Déconnexion : révoque tous les tokens actifs de la famille du token présenté.
     * Ne dit jamais si le token existait : se déconnecter est toujours un succès.
     * Une seule instruction SQL : atomique sans avoir besoin d'une transaction explicite.
     */
    public void revokeFamilyOf(String presentedValue) {
        if (presentedValue == null || presentedValue.isBlank()) {
            return;
        }
        queries.revokeFamilyOfToken(hash(presentedValue), clock.instant());
    }

    /** Renvoie null si le token n'était pas utilisable (résultat vide de la requête atomique). */
    private RotationResult rotateInTransaction(String presentedHash) {
        Instant now = clock.instant();

        Optional<RotatedToken> revoked = queries.revokeIfActive(presentedHash, now);
        if (revoked.isEmpty()) {
            return null;
        }

        RotatedToken old = revoked.get();
        IssuedRefreshToken issued = issue(users.getReferenceById(old.userId()), old.familyId(), now);
        return new RotationResult(old.userId(), issued);
    }

    private void handleRejectedToken(String presentedHash) {
        Optional<TokenState> state = queries.findState(presentedHash);
        if (state.isPresent() && state.get().isRevoked()) {
            int revoked = queries.revokeFamily(state.get().familyId(), clock.instant());
            log.warn("Réutilisation d'un refresh token détectée : familyId={}, tokens révoqués={}",
                    state.get().familyId(), revoked);
        }
    }

    /** Fabrique un token, le sauvegarde (empreinte seulement) et renvoie sa valeur en clair, une seule fois. */
    private IssuedRefreshToken issue(User user, UUID familyId, Instant now) {
        Instant expiresAt = now.plus(properties.refreshTokenTtl());
        String value = generateValue();

        refreshTokens.saveAndFlush(new RefreshToken(user, hash(value), familyId, now, expiresAt));
        return new IssuedRefreshToken(value, expiresAt);
    }

    private String generateValue() {
        byte[] bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String hash(String tokenValue) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(tokenValue.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }
}