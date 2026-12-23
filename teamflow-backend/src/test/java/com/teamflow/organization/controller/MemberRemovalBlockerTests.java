package com.teamflow.organization.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.teamflow.TestcontainersConfiguration;
import com.teamflow.auth.service.JwtService;
import com.teamflow.organization.dto.CreateOrganizationRequest;
import com.teamflow.organization.entity.OrganizationMember;
import com.teamflow.organization.entity.OrganizationRole;
import com.teamflow.organization.repository.OrganizationMemberRepository;
import com.teamflow.organization.repository.OrganizationRepository;
import com.teamflow.organization.service.MemberRemovalBlocker;
import com.teamflow.organization.service.OrganizationService;
import com.teamflow.organization.service.RemovalBlocker;
import com.teamflow.user.entity.User;
import com.teamflow.user.repository.UserRepository;


@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class MemberRemovalBlockerTests {

    @TestConfiguration
    static class StubBlockerConfig {

        @Bean
        MemberRemovalBlocker stubBlocker() {
            return (organizationId, userId) -> List.of(
                    new RemovalBlocker("PROJECT", UUID.fromString("00000000-0000-0000-0000-000000000001"),
                            "Projet Phare"));
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository users;

    @Autowired
    private OrganizationRepository organizations;

    @Autowired
    private OrganizationMemberRepository members;

    @Autowired
    private OrganizationService organizationService;

    @Autowired
    private JwtService jwtService;

    @Test
    void aRemovalIsRefusedWithTheListOfBlockingResponsibilities() throws Exception {
        User alice = users.saveAndFlush(new User("alice@example.com", "x".repeat(60), "Alice", "Martin"));
        User bob = users.saveAndFlush(new User("bob@example.com", "x".repeat(60), "Bob", "Durand"));
        UUID id = organizationService.create(alice.getId(), new CreateOrganizationRequest("Acme", null)).id();
        members.saveAndFlush(new OrganizationMember(organizations.getReferenceById(id), bob,
                OrganizationRole.MEMBER, Instant.parse("2026-12-21T10:00:00Z")));

        mockMvc.perform(delete("/api/organizations/" + id + "/members/" + bob.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtService.issueAccessToken(alice.getId()).value()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MEMBER_REMOVAL_BLOCKED"))
                .andExpect(jsonPath("$.blockers[0].kind").value("PROJECT"))
                .andExpect(jsonPath("$.blockers[0].name").value("Projet Phare"));

        assertThat(members.existsByOrganizationIdAndUserId(id, bob.getId())).isTrue();
    }
}