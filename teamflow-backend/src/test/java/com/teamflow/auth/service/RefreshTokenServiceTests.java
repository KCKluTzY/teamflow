package com.teamflow.auth.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import com.teamflow.TestcontainersConfiguration;
import com.teamflow.auth.config.TeamflowSecurityProperties;
import com.teamflow.auth.entity.RefreshToken;
import com.teamflow.auth.repository.RefreshTokenRepository;
import com.teamflow.user.entity.User;
import com.teamflow.user.repository.UserRepository;

/** Vérifie la création des refresh tokens : aléa, stockage de l'empreinte seule, familles, durée de vie. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class RefreshTokenServiceTests {

    @Autowired
    private RefreshTokenService service;

    @Autowired
    private RefreshTokenRepository tokens;

    @Autowired
    private UserRepository users;

    @Autowired
    private TeamflowSecurityProperties properties;

    private User newUser() {
        return users.saveAndFlush(new User("alice@example.com", "x".repeat(60), "Alice", "Martin"));
    }

    @Test
    void hashMatchesTheKnownSha256TestVector() {
        // Vecteur de test publié du standard SHA-256 : l'empreinte de "abc"
        assertThat(RefreshTokenService.hash("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void tokenValueIsRandomAndUrlSafe() {
        User user = newUser();

        String first = service.startNewFamily(user).value();
        String second = service.startNewFamily(user).value();

        assertThat(first).hasSize(43).matches("[A-Za-z0-9_-]+").isNotEqualTo(second);
    }

    @Test
    void storesOnlyTheHashNeverTheValue() {
        RefreshTokenService.IssuedRefreshToken issued = service.startNewFamily(newUser());

        RefreshToken stored = tokens.findByTokenHash(RefreshTokenService.hash(issued.value())).orElseThrow();

        assertThat(stored.getTokenHash()).hasSize(64).isNotEqualTo(issued.value());
        // La valeur en clair ne retrouve rien : elle n'est nulle part en base
        assertThat(tokens.findByTokenHash(issued.value())).isEmpty();
    }

    @Test
    void eachLoginStartsANewFamily() {
        User user = newUser();

        String first = service.startNewFamily(user).value();
        String second = service.startNewFamily(user).value();

        RefreshToken firstStored = tokens.findByTokenHash(RefreshTokenService.hash(first)).orElseThrow();
        RefreshToken secondStored = tokens.findByTokenHash(RefreshTokenService.hash(second)).orElseThrow();
        assertThat(firstStored.getFamilyId()).isNotEqualTo(secondStored.getFamilyId());
    }

    @Test
    void expiryMatchesTheConfiguredLifetime() {
        RefreshTokenService.IssuedRefreshToken issued = service.startNewFamily(newUser());

        RefreshToken stored = tokens.findByTokenHash(RefreshTokenService.hash(issued.value())).orElseThrow();

        assertThat(java.time.Duration.between(stored.getCreatedAt(), stored.getExpiresAt()))
                .isEqualTo(properties.refreshTokenTtl());
    }
}