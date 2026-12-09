package com.teamflow.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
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

import com.jayway.jsonpath.JsonPath;
import com.teamflow.TestcontainersConfiguration;

import jakarta.servlet.http.Cookie;


@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RefreshLogoutControllerTests {

    private static final String PASSWORD = "correct-horse-battery";
    private static final String ORIGIN = "http://localhost:4200";   
    private static final String COOKIE_NAME = "refresh_token";

    private record Session(String accessToken, String refreshToken) {
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void cleanDatabase() {
        jdbc.update("DELETE FROM refresh_token");
        jdbc.update("DELETE FROM app_user");
    }

    private ResultActions postJson(String url, String json) throws Exception {
        return mockMvc.perform(post(url)
                .contentType(MediaType.APPLICATION_JSON)
                .characterEncoding("UTF-8")
                .content(json));
    }

    private static String cookieValue(String setCookie) {
        String prefix = COOKIE_NAME + "=";
        int start = setCookie.indexOf(prefix) + prefix.length();
        return setCookie.substring(start, setCookie.indexOf(';', start));
    }

    private Session login() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        postJson("/api/auth/register",
                "{\"email\":\"%s\",\"password\":\"%s\",\"firstName\":\"Marie\",\"lastName\":\"Test\"}"
                        .formatted(email, PASSWORD)).andExpect(status().isCreated());
        MvcResult result = postJson("/api/auth/login", "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD))
                .andExpect(status().isOk()).andReturn();
        return new Session(
                JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken"),
                cookieValue(result.getResponse().getHeader(HttpHeaders.SET_COOKIE)));
    }

    private ResultActions refreshWith(String refreshToken) throws Exception {
        return mockMvc.perform(post("/api/auth/refresh")
                .header(HttpHeaders.ORIGIN, ORIGIN)
                .cookie(new Cookie(COOKIE_NAME, refreshToken)));
    }

    private ResultActions logoutWith(String refreshToken) throws Exception {
        return mockMvc.perform(post("/api/auth/logout")
                .header(HttpHeaders.ORIGIN, ORIGIN)
                .cookie(new Cookie(COOKIE_NAME, refreshToken)));
    }

    private int activeTokens() {
        return jdbc.queryForObject("SELECT count(*) FROM refresh_token WHERE revoked_at IS NULL", Integer.class);
    }

    @Test
    void refreshReturnsANewAccessTokenAndRotatesTheCookie() throws Exception {
        Session session = login();

        MvcResult result = refreshWith(session.refreshToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andReturn();

        String setCookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/auth", "Max-Age=604800");
        assertThat(cookieValue(setCookie)).isNotEqualTo(session.refreshToken());
        assertThat(result.getResponse().getContentAsString()).doesNotContain(cookieValue(setCookie));
        assertThat(activeTokens()).isEqualTo(1);
    }

    @Test
    void theAccessTokenIssuedByRefreshIsAccepted() throws Exception {
        Session session = login();

        String newAccessToken = JsonPath.read(
                refreshWith(session.refreshToken()).andExpect(status().isOk()).andReturn()
                        .getResponse().getContentAsString(), "$.accessToken");
        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + newAccessToken))
                .andExpect(status().isOk());
    }

    @Test
    void theNewRefreshTokenCanBeRotatedAgain() throws Exception {
        Session session = login();
        String second = cookieValue(refreshWith(session.refreshToken()).andExpect(status().isOk())
                .andReturn().getResponse().getHeader(HttpHeaders.SET_COOKIE));

        refreshWith(second).andExpect(status().isOk());
    }

    @Test
    void reusingARotatedTokenIsRejectedAndKillsTheNewOneToo() throws Exception {
        Session session = login();
        String second = cookieValue(refreshWith(session.refreshToken()).andExpect(status().isOk())
                .andReturn().getResponse().getHeader(HttpHeaders.SET_COOKIE));
        refreshWith(session.refreshToken())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));
        refreshWith(second).andExpect(status().isUnauthorized());
        assertThat(activeTokens()).isZero();
    }

    @Test
    void refreshWithoutCookieIsRejectedAndClearsTheCookie() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/refresh").header(HttpHeaders.ORIGIN, ORIGIN))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"))
                .andReturn();

        assertThat(result.getResponse().getHeader(HttpHeaders.SET_COOKIE)).contains("refresh_token=", "Max-Age=0");
    }

    @Test
    void refreshWithAnUnknownTokenIsRejected() throws Exception {
        refreshWith("this-token-does-not-exist")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));
    }


    @Test
    void refreshWithoutOriginIsForbidden() throws Exception {
        Session session = login();

        mockMvc.perform(post("/api/auth/refresh").cookie(new Cookie(COOKIE_NAME, session.refreshToken())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ORIGIN_NOT_ALLOWED"));
    }

    @Test
    void refreshFromAForeignOriginIsForbidden() throws Exception {
        Session session = login();

        mockMvc.perform(post("/api/auth/refresh")
                .header(HttpHeaders.ORIGIN, "https://evil.example")
                .cookie(new Cookie(COOKIE_NAME, session.refreshToken())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ORIGIN_NOT_ALLOWED"));
    }

    @Test
    void aForbiddenOriginDoesNotConsumeTheToken() throws Exception {
        Session session = login();

        mockMvc.perform(post("/api/auth/refresh")
                .header(HttpHeaders.ORIGIN, "https://evil.example")
                .cookie(new Cookie(COOKIE_NAME, session.refreshToken())))
                .andExpect(status().isForbidden());

        refreshWith(session.refreshToken()).andExpect(status().isOk());
    }

    @Test
    void refreshAcceptsTheRefererWhenOriginIsAbsent() throws Exception {
        Session session = login();

        mockMvc.perform(post("/api/auth/refresh")
                .header(HttpHeaders.REFERER, ORIGIN + "/projects")
                .cookie(new Cookie(COOKIE_NAME, session.refreshToken())))
                .andExpect(status().isOk());
    }


    @Test
    void logoutRevokesTheTokenAndClearsTheCookie() throws Exception {
        Session session = login();

        MvcResult result = logoutWith(session.refreshToken()).andExpect(status().isNoContent()).andReturn();

        assertThat(result.getResponse().getHeader(HttpHeaders.SET_COOKIE))
                .contains("refresh_token=", "Max-Age=0", "Path=/api/auth", "HttpOnly");
        assertThat(activeTokens()).isZero();
        refreshWith(session.refreshToken()).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRevokesTheWholeFamilyNotJustTheLatestToken() throws Exception {
        Session session = login();
        String latest = cookieValue(refreshWith(session.refreshToken()).andExpect(status().isOk())
                .andReturn().getResponse().getHeader(HttpHeaders.SET_COOKIE));

        logoutWith(latest).andExpect(status().isNoContent());

        assertThat(activeTokens()).isZero();
    }

    @Test
    void logoutOnlyAffectsTheCurrentSession() throws Exception {
        Session first = login();
        Session second = login();

        logoutWith(first.refreshToken()).andExpect(status().isNoContent());
        refreshWith(second.refreshToken()).andExpect(status().isOk());
    }

    @Test
    void logoutWithoutCookieStillSucceeds() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/logout").header(HttpHeaders.ORIGIN, ORIGIN))
                .andExpect(status().isNoContent()).andReturn();

        assertThat(result.getResponse().getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");
    }

    @Test
    void logoutWithAnUnknownTokenStillSucceeds() throws Exception {
        logoutWith("this-token-does-not-exist").andExpect(status().isNoContent());
    }

    @Test
    void logoutFromAForeignOriginIsForbiddenAndRevokesNothing() throws Exception {
        Session session = login();

        mockMvc.perform(post("/api/auth/logout")
                .header(HttpHeaders.ORIGIN, "https://evil.example")
                .cookie(new Cookie(COOKIE_NAME, session.refreshToken())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ORIGIN_NOT_ALLOWED"));

        assertThat(activeTokens()).isEqualTo(1);
    }
}