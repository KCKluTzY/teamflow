package com.teamflow.auth.config;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Paramètres de sécurité de TeamFlow, lus depuis la configuration ({@code teamflow.security.*}).
 * @param jwtSecret       secret de signature des JWT (HS256), 32 octets minimum, jamais écrit dans le dépôt
 * @param issuer          émetteur des tokens (claim {@code iss})
 * @param audience        destinataire des tokens (claim {@code aud}) : seul cette API doit les accepter
 * @param accessTokenTtl  durée de vie du token d'accès (15 minutes)
 * @param refreshTokenTtl durée de vie du refresh token (7 jours)
 * @param allowedOrigins  origines autorisées pour les requêtes utilisant le cookie (protection CSRF)
 * @param cookieSecure    envoie le cookie uniquement en HTTPS (désactivé seulement en développement local)
 */

@ConfigurationProperties(prefix = "teamflow.security")
public record TeamflowSecurityProperties (
    String jwtSecret,
    String issuer,
    String audience,
    Duration accessTokenTtl,
    Duration refreshTokenTtl,
    List<String> allowedOrigins,
    boolean cookieSecure){

        private static final int MIN_SECRET_BYTES = 32;

        public TeamflowSecurityProperties {
            if(jwtSecret == null || jwtSecret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES){
                throw new IllegalArgumentException(
                    "teamflow.security.jwt-secret doit contenir au moins " + MIN_SECRET_BYTES + "octets");
            }
            requireText(issuer, "issuer");
            requireText(audience, "audience");
            requirePositive(accessTokenTtl, "acces-token-ttl");
            requirePositive(refreshTokenTtl, "refresh-token-ttl");
            if (allowedOrigins == null || allowedOrigins.isEmpty()){
                throw new IllegalArgumentException("teamflow.security.allowed-origins ne doit pas être vide");
            }
            allowedOrigins = List.copyOf(allowedOrigins);
        }

        private static void requireText(String value, String name){
            if ( value == null || value.isBlank()){
                throw new IllegalArgumentException("teamflow.security" + name + " est obligatoire ");
            }
        }

        private static void requirePositive(Duration value, String name) {
            if ( value == null || value.isZero() ||value.isNegative()){
                throw new IllegalArgumentException("teamflow.security" + name + "doit être une durée positive");
            }
        }

        @Override
        public String toString(){
            return "TeamflowSecurityProperties[issuer=" + issuer + ", audience=" + audience
                    + ", accessTokenTtl=" + accessTokenTtl + ",refreshTokenTtl=" + refreshTokenTtl
                    +", cookieSecrure=" + cookieSecure + ", jwtSecret = ****]";
        }
    }