package com.teamflow;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.teamflow.auth.service.JwtService;
import com.teamflow.user.entity.User;
import com.teamflow.user.repository.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class NoAdminAreaTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository users;

    @Autowired
    private JwtService jwtService;

    @Test
    void anonymousVisitorsAreRejectedOnAnyAdminPath() throws Exception {
        mockMvc.perform(get("/api/admin")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/admin")).andExpect(status().isUnauthorized());
    }

    @Test
    void authenticatedUsersFindNoAdminArea() throws Exception {
        User user = users.saveAndFlush(
                new User(UUID.randomUUID() + "@example.com", "x".repeat(60), "Alice", "Martin"));
        String bearer = "Bearer " + jwtService.issueAccessToken(user.getId()).value();

        for (String path : new String[] { "/api/admin", "/api/admin/users", "/admin" }) {
            mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isNotFound());
        }
    }
}