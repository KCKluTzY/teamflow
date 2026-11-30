package com.teamflow.auth.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.teamflow.auth.config.TeamflowSecurityProperties;

class JwtServiceTests {
    
    private static final String SECRET = "unit-test-secret-of-at-least-32-bytes-0123456789";
    private static final Instant NOW = Instant.parse("2026-11-26T10:00:00Z");
    private static final UUID USER_ID = UUID.fromString("11111111-2222-3333-4444-555555555555");

    private final SecretKey key = new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");

    private final TeamflowSecurityProperties properties = new TeamflowSecurityProperties(
        SECRET, "teamflow", "teamflow-api", Duration.ofMinutes(15), Duration.ofDays(7) , 
        List.of("http://localhost:4200"), false);

    private final JwtService service = new JwtService(
        new NimbusJwtEncoder(new ImmutableSecret<>(key)), properties, Clock.fixed(NOW, ZoneOffset.UTC));
    
    private final NimbusJwtDecoder decoder = buildDecoder();

    private NimbusJwtDecoder buildDecoder(){
        NimbusJwtDecoder nimbus = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        nimbus.setJwtValidator(token -> OAuth2TokenValidatorResult.success());
        return nimbus;
    }

    @Test 
    void issuesTokenWithExpectedClaims() {
        Jwt jwt = decoder.decode(service.issueAccessToken(USER_ID).value());

        assertThat(jwt.getClaimAsString("iss")).isEqualTo("teamflow");
        assertThat(jwt.getAudience()).containsExactly("teamflow-api");
        assertThat(jwt.getSubject()).isEqualTo(USER_ID.toString());
        assertThat(jwt.getHeaders()).containsEntry("alg", "HS256");
    }

    @Test
    void tokenExpiresAfterConfiguredDuration(){
        JwtService.AccessToken token = service.issueAccessToken(USER_ID);
        Jwt jwt = decoder.decode(token.value());

        assertThat(jwt.getIssuedAt()).isEqualTo(NOW);
        assertThat(jwt.getExpiresAt()).isEqualTo(NOW.plus(Duration.ofMinutes(15)));
        assertThat(token.expiresAt()).isEqualTo(jwt.getExpiresAt());
    }

    @Test
    void eachTokenHasItsOwnId(){
        Jwt first = decoder.decode(service.issueAccessToken(USER_ID).value());
        Jwt second = decoder.decode(service.issueAccessToken(USER_ID).value());

        assertThat(first.getId()).isNotBlank().isNotEqualTo(second.getId());
    }

    @Test 
    void tokenCarriesNorole(){
        Jwt jwt = decoder.decode(service.issueAccessToken(USER_ID).value());

        assertThat(jwt.getClaims()).doesNotContainKeys("roles","role", "scope", "scp", "authorities");
    }
}
