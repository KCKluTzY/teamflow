package com.teamflow.auth.config;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

@Configuration
@EnableConfigurationProperties(TeamflowSecurityProperties.class)
public class JwtConfig {
    private static final Duration CLOCK_SKEW = Duration.ofSeconds(5);

    @Bean 
    Clock clock(){
        return Clock.systemUTC();
    }

    // Clé signature construite à partir du secret configuré.
    @Bean 
    SecretKey jwSecretKey(TeamflowSecurityProperties properties){
        byte[] keyBytes = properties.jwtSecret().getBytes(StandardCharsets.UTF_8);
        return new SecretKeySpec(keyBytes, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtSecretKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtSecretKey));
    }

    /** Vérifie les tokens reçus, avec des règles strictes. Un token n'est accepté que si TOUTES les conditions suivantes sont réunies :
    -il est signé en HS256 avec notre secret (l'algorithme est imposé : un token déclarant @code alg: none} ou un autre algorithme est refusé) ;
    -il a une date d'émission et une date d'expiration, et il n'est pas expiré ;
    -son émetteur ({@code iss}) et son destinataire ({@code aud}) sont les nôtres; 
    -son sujet ({@code sub}) est un UUID valide.*/

    @Bean
    JwtDecoder jwtDecoder(SecretKey jwSecretKey, TeamflowSecurityProperties properties){
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwSecretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();

        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
            new JwtTimestampValidator(CLOCK_SKEW),
            new JwtIssuerValidator(properties.issuer()),
            audienceValidator(properties.audience()),
            claimPresent(JwtClaimNames.IAT),
            claimPresent(JwtClaimNames.EXP),
            subjectIsUuid()));
        
        return decoder;
    }

    private static OAuth2TokenValidator<Jwt> audienceValidator(String expectedAudience){
        return new JwtClaimValidator<List<String>>(JwtClaimNames.AUD,
            audience -> audience != null && audience.contains(expectedAudience));
    }

    private static OAuth2TokenValidator<Jwt> claimPresent(String claimName){
        return new JwtClaimValidator<Object>(claimName, value -> value != null);
    }

    private static OAuth2TokenValidator<Jwt> subjectIsUuid(){
        return new JwtClaimValidator<String>(JwtClaimNames.SUB, subject -> {
            if ( subject == null){
                return false;
            }
            try{
                UUID.fromString(subject);
                return true;
            } catch (IllegalArgumentException e){
                return false;
            }
        });
    }
}
