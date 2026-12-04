package com.teamflow.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;
import com.teamflow.TestcontainersConfiguration;
import com.teamflow.auth.repository.RefreshTokenRepository;
import com.teamflow.auth.service.JwtService;
import com.teamflow.auth.service.RefreshTokenService;
import com.teamflow.user.entity.User;
import com.teamflow.user.repository.UserRepository;

/**
 * Tests de bout en bout de l'inscription, de la connexion et du profil : de la requête HTTP jusqu'à la base.
 *
 * <p>Chaque test est annulé à la fin ({@code @Transactional}) : les comptes créés ne se mélangent pas
 * d'un test à l'autre.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class AuthControllerTests {

    private static final String VALID_PASSWORD = "correct-horse-battery";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository users;

    @Autowired
    private RefreshTokenRepository refreshTokens;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager entityManager;

    // ---------- outils de test ----------

    private ResultActions postJson(String url, String json) throws Exception {
        return mockMvc.perform(post(url)
                .contentType(MediaType.APPLICATION_JSON)
                .characterEncoding("UTF-8")
                .content(json));
    }

    private static String registerJson(String email, String password) {
        return "{\"email\":\"%s\",\"password\":\"%s\",\"firstName\":\"Quentin\",\"lastName\":\"Molin\"}"
                .formatted(email, password);
    }

    private static String loginJson(String email, String password) {
        return "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password);
    }

    /** Extrait la valeur du cookie « refresh_token » d'un en-tête Set-Cookie. */
    private static String refreshCookieValue(String setCookie) {
        String prefix = "refresh_token=";
        int start = setCookie.indexOf(prefix) + prefix.length();
        return setCookie.substring(start, setCookie.indexOf(';', start));
    }

    private String registerAndLoginThenGetAccessToken(String email) throws Exception {
        postJson("/api/auth/register", registerJson(email, VALID_PASSWORD)).andExpect(status().isCreated());
        MvcResult login = postJson("/api/auth/login", loginJson(email, VALID_PASSWORD))
                .andExpect(status().isOk()).andReturn();
        return JsonPath.read(login.getResponse().getContentAsString(), "$.accessToken");
    }

    // ---------- inscription ----------

    @Test
    void registersUserWithoutReturningThePassword() throws Exception {
        MvcResult result = postJson("/api/auth/register", registerJson("Quentin@Example.com", VALID_PASSWORD))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.email").value("quentin@example.com"))
                .andReturn();

        assertThat(result.getResponse().getContentAsString()).doesNotContain("password", "Hash");
        User saved = users.findByEmail("quentin@example.com").orElseThrow();
        // Un hash BCrypt commence par $2 ; le mot de passe en clair n'est jamais stocké
        assertThat(saved.getPasswordHash()).startsWith("$2").isNotEqualTo(VALID_PASSWORD);
    }

    @Test
    void rejectsAnEmailAlreadyUsedIgnoringCase() throws Exception {
        postJson("/api/auth/register", registerJson("a@example.com", VALID_PASSWORD)).andExpect(status().isCreated());

        postJson("/api/auth/register", registerJson("A@EXAMPLE.COM", VALID_PASSWORD))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_USED"));
    }

    @Test
    void rejectsAPasswordShorterThanEightCharacters() throws Exception {
        postJson("/api/auth/register", registerJson("a@example.com", "short"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    void rejectsAPasswordOverTheBcryptLimit() throws Exception {
        postJson("/api/auth/register", registerJson("a@example.com", "a".repeat(73)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    void acceptsAPasswordOfExactlySeventyTwoBytes() throws Exception {
        postJson("/api/auth/register", registerJson("a@example.com", "a".repeat(72)))
                .andExpect(status().isCreated());
    }

    @Test
    void countsBytesNotCharactersForTheLimit() throws Exception {
        // « é » pèse 2 octets en UTF-8 : 36 caractères = 72 octets (accepté), 37 = 74 octets (refusé)
        postJson("/api/auth/register", registerJson("a@example.com", "é".repeat(36)))
                .andExpect(status().isCreated());
        postJson("/api/auth/register", registerJson("b@example.com", "é".repeat(37)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsAnInvalidEmail() throws Exception {
        postJson("/api/auth/register", registerJson("not-an-email", VALID_PASSWORD))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").exists());
    }

    // ---------- connexion ----------

    @Test
    void loginReturnsAnAccessTokenAndAHardenedRefreshCookie() throws Exception {
        postJson("/api/auth/register", registerJson("quentin@example.com", VALID_PASSWORD))
                .andExpect(status().isCreated());

        MvcResult result = postJson("/api/auth/login", loginJson("quentin@example.com", VALID_PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andReturn();

        String cookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(cookie).contains("refresh_token=", "HttpOnly", "Secure", "SameSite=Strict",
                "Path=/api/auth", "Max-Age=604800");
        // Le refresh token ne doit jamais apparaître dans le corps de la réponse
        assertThat(result.getResponse().getContentAsString()).doesNotContain(refreshCookieValue(cookie));
    }

    @Test
    void loginStoresOnlyTheHashOfTheRefreshToken() throws Exception {
        postJson("/api/auth/register", registerJson("quentin@example.com", VALID_PASSWORD))
                .andExpect(status().isCreated());

        MvcResult result = postJson("/api/auth/login", loginJson("quentin@example.com", VALID_PASSWORD))
                .andExpect(status().isOk()).andReturn();

        String value = refreshCookieValue(result.getResponse().getHeader(HttpHeaders.SET_COOKIE));
        assertThat(refreshTokens.findByTokenHash(RefreshTokenService.hash(value))).isPresent();
        assertThat(refreshTokens.findByTokenHash(value)).isEmpty();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM refresh_token", Integer.class)).isEqualTo(1);
    }

    @Test
    void loginFailsWithAWrongPassword() throws Exception {
        postJson("/api/auth/register", registerJson("quentin@example.com", VALID_PASSWORD))
                .andExpect(status().isCreated());

        postJson("/api/auth/login", loginJson("quentin@example.com", "wrong-password-123"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void unknownEmailAndWrongPasswordGiveTheSameAnswer() throws Exception {
        postJson("/api/auth/register", registerJson("quentin@example.com", VALID_PASSWORD))
                .andExpect(status().isCreated());

        String wrongPassword = postJson("/api/auth/login", loginJson("quentin@example.com", "wrong-password-123"))
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        String unknownEmail = postJson("/api/auth/login", loginJson("nobody@example.com", "wrong-password-123"))
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();

        // Aucune différence observable : on ne peut pas deviner quels comptes existent
        assertThat(unknownEmail).isEqualTo(wrongPassword);
    }

        @Test
    void loginFailsForADisabledAccount() throws Exception {
        postJson("/api/auth/register", registerJson("quentin@example.com", VALID_PASSWORD))
                .andExpect(status().isCreated());
        jdbc.update("UPDATE app_user SET enabled = false WHERE email = ?", "quentin@example.com");

        // Le UPDATE SQL contourne Hibernate : on vide le cache de session pour que le login relise la base
        entityManager.flush();
        entityManager.clear();

        postJson("/api/auth/login", loginJson("quentin@example.com", VALID_PASSWORD))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginRejectsAPasswordOverTheByteLimitWithTheGenericError() throws Exception {
        postJson("/api/auth/register", registerJson("quentin@example.com", VALID_PASSWORD))
                .andExpect(status().isCreated());

        postJson("/api/auth/login", loginJson("quentin@example.com", "a".repeat(73)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    // ---------- profil de l'utilisateur connecté ----------

    @Test
    void meReturnsTheProfileOfTheAuthenticatedUser() throws Exception {
        String token = registerAndLoginThenGetAccessToken("quentin@example.com");

        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("quentin@example.com"))
                .andExpect(jsonPath("$.firstName").value("Quentin"));
    }

    @Test
    void meRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/users/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void meRejectsATokenForAnUnknownUser() throws Exception {
        // Token parfaitement valide, mais l'utilisateur n'existe pas (supprimé depuis, par exemple)
        String token = jwtService.issueAccessToken(UUID.randomUUID()).value();

        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }
}