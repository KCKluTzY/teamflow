package com.teamflow.auth.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.teamflow.TestcontainersConfiguration;

/**
 * Vérifie que le décodeur de JWT de l'application refuse les tokens falsifiés ou invalides.
 *
 * <p>Pour chaque attaque ou erreur plausible, on fabrique un token défectueux et on vérifie que le
 * décodeur le rejette. Un seul token valide est accepté : c'est la preuve que la validation est stricte.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class JwtValidationTests {
    @Autowired
    private JwtDecoder decoder;

    @Autowired
    private JwtEncoder encoder;

    @Autowired
    private TeamflowSecurityProperties properties;

    private JwtClaimsSet.Builder validClaims(){
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        return JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .audience(List.of(properties.audience()))
                .subject(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(now.plus(Duration.ofMinutes(15)))
                .id(UUID.randomUUID().toString());
    }

    private String sign(JwtClaimsSet claims){
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();  
    }

    private void assertRejected(String token){
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void acceptsValidToken(){
        assertThat(decoder.decode(sign(validClaims().build())).getSubject()).isNotBlank();
    }

    @Test
    void rejectsExpiredToken(){
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        JwtClaimsSet claims = validClaims()
            .issuedAt(now.minus(Duration.ofHours(2)))
            .expiresAt(now.minus(Duration.ofHours(1)))
            .build();

        assertRejected(sign(claims));
    }

    @Test 
    void rejectsTokenWithoutExpiration(){
        assertRejected(sign(validClaims().claims(claims -> claims.remove("exp")).build()));
    }

    @Test 
    void rejectWrongIssuer(){
        assertRejected(sign(validClaims().issuer("someone-else").build()));
    }

    @Test 
    void rejectsWrongAudience(){
        assertRejected(sign(validClaims().audience(List.of("another-api")).build()));
    }

    @Test 
    void rejectsMissingSubject(){
        assertRejected(sign(validClaims().claims(claims -> claims.remove("sub")).build()));
    }

    @Test 
    void rejectsSubjectThatIsNotAUuid(){
        assertRejected(sign(validClaims().subject("not-a-uuid").build()));
    }

    @Test 
    void rejectsTokenSignedWithAnotherKey(){
        SecretKey otherKey = new SecretKeySpec(
            "another-secret-of-at-least-32-bytes-9876543210".getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        JwtEncoder othEncoder = new NimbusJwtEncoder(new ImmutableSecret<>(otherKey));
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        
        String forged = othEncoder.encode(JwtEncoderParameters.from(header, validClaims().build())).getTokenValue();

        assertRejected(forged);
    }

    @Test 
    void rejectsTokenUsingAnotherAlgortithm(){

        SecretKey longKey = new SecretKeySpec("k".repeat(64).getBytes(StandardCharsets.UTF_8), "HmacSHA512");
        JwtEncoder hs512Encoder = new NimbusJwtEncoder(new ImmutableSecret<>(longKey));
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS512).build();

        String token = hs512Encoder.encode(JwtEncoderParameters.from(header, validClaims().build())).getTokenValue();

        assertRejected(token);
    }

    @Test 
    void rejectsUnsignedToken() {
        // Attaque classique : un token qui prétend n'avoir « aucun » algorithme de signature
        Base64.Encoder base64 = Base64.getUrlEncoder().withoutPadding();
        String header = base64.encodeToString("{\"alg\":\"none\"}".getBytes(StandardCharsets.UTF_8));
        String payload = base64.encodeToString(("{\"iss\":\"" + properties.issuer() + "\",\"aud\":[\""
                + properties.audience() + "\"],\"sub\":\"" + UUID.randomUUID() + "\",\"exp\":9999999999}")
                .getBytes(StandardCharsets.UTF_8));

        assertRejected(header + "." + payload + ".");
    }

     @Test
    void rejectsMalformedToken() {
        assertRejected("this-is-not-a-jwt");
    }
}
