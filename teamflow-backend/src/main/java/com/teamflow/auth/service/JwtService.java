package com.teamflow.auth.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.teamflow.auth.config.TeamflowSecurityProperties;

/**
 * Fabrique les tokens d'accès (JWT) remis aux utilisateurs connectés.
 * Le token contient uniquement l'identité de l'utilisateur ({@code sub}) et ses dates de validité.
 * Il ne contient aucun rôle : les rôles dépendent du contexte (organisation, projet) 
 * et sont relus en base à chaque requête. Ainsi, un changement de rôle est effectif immédiatement et non après l'expiration du token. */
@Service
public class JwtService {

    /* Token d'accès signé, et son instant d'expiration (utile à renvoyer au client). */
    public record AccessToken(String value, Instant expiresAt) {
    }

    private final JwtEncoder encoder;
    private final TeamflowSecurityProperties properties;
    private final Clock clock;

    public JwtService(JwtEncoder encoder, TeamflowSecurityProperties properties, Clock clock) {
        this.encoder = encoder;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Émet un token d'accès pour un utilisateur.
     *
     * @param userId identifiant de l'utilisateur, placé dans le claim {@code sub}
     */
    public AccessToken issueAccessToken(UUID userId) {
        // Les dates d'un JWT sont exprimées en secondes : on tronque pour que la valeur renvoyée
        // soit identique à celle qui est écrite dans le token.
        Instant issuedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        Instant expiresAt = issuedAt.plus(properties.accessTokenTtl());

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .audience(List.of(properties.audience()))
                .subject(userId.toString())
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                // Identifiant unique du token : utile pour tracer une requête dans les journaux
                .id(UUID.randomUUID().toString())
                .build();

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new AccessToken(token, expiresAt);
    }
}