package com.teamflow.auth.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.teamflow.auth.exception.OriginNotAllowedException;

/**
 * Tests unitaires du contrôle d'origine : pas de Spring, pas de base, instantanés.
 * On instancie l'interceptor à la main avec une configuration minimale.
 */
class OriginCheckInterceptorTests {

    private static final String ALLOWED = "http://localhost:4200";

    // Même ordre de paramètres que ton record TeamflowSecurityProperties
    // (secret ≥ 32 caractères, sinon la validation du record refuse la construction)
    private final OriginCheckInterceptor interceptor = new OriginCheckInterceptor(new TeamflowSecurityProperties(
            "x".repeat(32), "teamflow", "teamflow-api", Duration.ofMinutes(15), Duration.ofDays(7),
            List.of(ALLOWED), false));

    /** Simule une requête POST avec (ou sans) les en-têtes Origin et Referer. */
    private boolean check(String origin, String referer) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/refresh");
        if (origin != null) {
            request.addHeader(HttpHeaders.ORIGIN, origin);
        }
        if (referer != null) {
            request.addHeader(HttpHeaders.REFERER, referer);
        }
        return interceptor.preHandle(request, new MockHttpServletResponse(), new Object());
    }

    @Test
    void acceptsAnAllowedOrigin() {
        assertThat(check(ALLOWED, null)).isTrue();
    }

    @Test
    void rejectsAForeignOrigin() {
        assertThatThrownBy(() -> check("https://evil.example", null)).isInstanceOf(OriginNotAllowedException.class);
    }

    @Test
    void rejectsTheOpaqueNullOrigin() {
        // Un document sandboxé ou une redirection inter-sites envoie littéralement "Origin: null"
        assertThatThrownBy(() -> check("null", null)).isInstanceOf(OriginNotAllowedException.class);
    }

    @Test
    void rejectsARequestWithNeitherOriginNorReferer() {
        assertThatThrownBy(() -> check(null, null)).isInstanceOf(OriginNotAllowedException.class);
    }

    @Test
    void fallsBackToTheOriginOfTheReferer() {
        assertThat(check(null, ALLOWED + "/login?next=%2Fprojects")).isTrue();
    }

    @Test
    void rejectsAForeignReferer() {
        assertThatThrownBy(() -> check(null, "https://evil.example/page")).isInstanceOf(OriginNotAllowedException.class);
    }

    @Test
    void originTakesPrecedenceOverReferer() {
        // Un Origin hostile n'est pas "rattrapé" par un Referer légitime
        assertThatThrownBy(() -> check("https://evil.example", ALLOWED + "/login"))
                .isInstanceOf(OriginNotAllowedException.class);
    }

    @Test
    void rejectsAMalformedReferer() {
        // "%%" est un encodage invalide : URI.create lève une exception, on refuse sans deviner
        assertThatThrownBy(() -> check(null, "ht!tp://%%")).isInstanceOf(OriginNotAllowedException.class);
    }

    @Test
    void doesNotAcceptADifferentPortOrScheme() {
        // Une origine = schéma + hôte + port. Changer l'un des trois change l'origine.
        assertThatThrownBy(() -> check("http://localhost:4201", null)).isInstanceOf(OriginNotAllowedException.class);
        assertThatThrownBy(() -> check("https://localhost:4200", null)).isInstanceOf(OriginNotAllowedException.class);
    }
}