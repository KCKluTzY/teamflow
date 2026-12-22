package com.teamflow.organization.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;
import com.teamflow.TestcontainersConfiguration;
import com.teamflow.auth.service.JwtService;
import com.teamflow.organization.entity.OrganizationMember;
import com.teamflow.organization.entity.OrganizationRole;
import com.teamflow.organization.repository.OrganizationMemberRepository;
import com.teamflow.organization.repository.OrganizationRepository;
import com.teamflow.user.entity.User;
import com.teamflow.user.repository.UserRepository;

/**
 * ORG_01 à ORG_04 de bout en bout. Les tests "isolation" jouent un attaquant : un utilisateur
 * authentifié et légitime, mais qui n'a rien à faire dans l'organisation d'un autre et essaie
 * son identifiant.
 *
 * Les utilisateurs sont créés directement en base et les tokens émis par JwtService : pas
 * besoin de passer par /register et /login à chaque test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class OrganizationControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository users;

    @Autowired
    private OrganizationRepository organizations;

    @Autowired
    private OrganizationMemberRepository members;

    @Autowired
    private JwtService jwtService;


    private User newUser(String email) {
        return users.saveAndFlush(new User(email, "x".repeat(60), "Alice", "Martin"));
    }

    private String bearer(User user) {
        return "Bearer " + jwtService.issueAccessToken(user.getId()).value();
    }

    private ResultActions create(User user, String json) throws Exception {
        return mockMvc.perform(post("/api/organizations")
                .header(HttpHeaders.AUTHORIZATION, bearer(user))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private UUID createOrganization(User owner, String name) throws Exception {
        String body = create(owner, "{\"name\":\"%s\",\"description\":\"Ancienne\"}".formatted(name))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.id"));
    }

    private void addMember(UUID organizationId, User user, OrganizationRole role) {
        members.saveAndFlush(new OrganizationMember(organizations.getReferenceById(organizationId), user, role,
                Instant.parse("2026-12-18T10:00:00Z")));
    }

    private ResultActions read(User user, UUID organizationId) throws Exception {
        return mockMvc.perform(get("/api/organizations/" + organizationId)
                .header(HttpHeaders.AUTHORIZATION, bearer(user)));
    }

    private ResultActions update(User user, UUID organizationId, String json) throws Exception {
        return mockMvc.perform(patch("/api/organizations/" + organizationId)
                .header(HttpHeaders.AUTHORIZATION, bearer(user))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }


    @Test
    void createsAnOrganizationAndMakesTheCallerItsOwner() throws Exception {
        User alice = newUser("alice@example.com");

        String body = create(alice, "{\"name\":\"  Acme  \",\"description\":\"Notre entreprise\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.name").value("Acme"))
                .andExpect(jsonPath("$.description").value("Notre entreprise"))
                .andExpect(jsonPath("$.myRole").value("OWNER"))
                .andReturn().getResponse().getContentAsString();

        UUID id = UUID.fromString(JsonPath.read(body, "$.id"));
        assertThat(members.findByOrganizationIdAndUserId(id, alice.getId()).orElseThrow().getRole())
                .isEqualTo(OrganizationRole.OWNER);
    }

    @Test
    void rejectsABlankOrTooLongName() throws Exception {
        User alice = newUser("alice@example.com");

        create(alice, "{\"name\":\"   \"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.name").exists());
        create(alice, "{\"name\":\"" + "a".repeat(101) + "\"}").andExpect(status().isBadRequest());

        assertThat(organizations.count()).isZero();
    }

    @Test
    void creationRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/organizations")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Acme\"}"))
                .andExpect(status().isUnauthorized());
    }


    @Test
    void listsOnlyMyOrganizationsSortedByName() throws Exception {
        User alice = newUser("alice@example.com");
        User bob = newUser("bob@example.com");
        createOrganization(alice, "Zeta");
        createOrganization(alice, "Acme");
        createOrganization(bob, "Secret"); // celle de Bob ne doit JAMAIS apparaître chez Alice

        mockMvc.perform(get("/api/organizations").header(HttpHeaders.AUTHORIZATION, bearer(alice)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("Acme"))
                .andExpect(jsonPath("$[1].name").value("Zeta"))
                .andExpect(jsonPath("$[0].myRole").value("OWNER"));
    }


    @Test
    void aMemberReadsTheOrganizationWithTheirOwnRole() throws Exception {
        User alice = newUser("alice@example.com");
        User bob = newUser("bob@example.com");
        UUID id = createOrganization(alice, "Acme");
        addMember(id, bob, OrganizationRole.MEMBER);

        read(bob, id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Acme"))
                .andExpect(jsonPath("$.myRole").value("MEMBER"));
    }

    @Test
    void isolation_aNonMemberCannotTellAnExistingOrganizationFromAnUnknownOne() throws Exception {
        User alice = newUser("alice@example.com");
        User bob = newUser("bob@example.com"); // utilisateur légitime, mais pas membre d'Acme
        UUID id = createOrganization(alice, "Acme");

        String existing = read(bob, id)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORGANIZATION_NOT_FOUND"))
                .andReturn().getResponse().getContentAsString();
        String unknown = read(bob, UUID.randomUUID())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORGANIZATION_NOT_FOUND"))
                .andReturn().getResponse().getContentAsString();

        // Même titre, même détail : aucun indice pour deviner que la première existe
        assertThat((String) JsonPath.read(existing, "$.detail")).isEqualTo(JsonPath.read(unknown, "$.detail"));
        assertThat((String) JsonPath.read(existing, "$.title")).isEqualTo(JsonPath.read(unknown, "$.title"));
    }

    @Test
    void anAdminUpdatesTheNameAndKeepsTheDescription() throws Exception {
        User alice = newUser("alice@example.com");
        User carol = newUser("carol@example.com");
        UUID id = createOrganization(alice, "Acme");
        addMember(id, carol, OrganizationRole.ADMIN);

        update(carol, id, "{\"name\":\"Acme Corp\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Acme Corp"))
                .andExpect(jsonPath("$.description").value("Ancienne")) 
                .andExpect(jsonPath("$.myRole").value("ADMIN"));
    }

    @Test
    void anEmptyDescriptionClearsIt() throws Exception {
        User alice = newUser("alice@example.com");
        UUID id = createOrganization(alice, "Acme");

        update(alice, id, "{\"description\":\"\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Acme"))
                .andExpect(jsonPath("$.description").doesNotExist());
    }

    @Test
    void aPlainMemberCannotUpdate() throws Exception {
        User alice = newUser("alice@example.com");
        User bob = newUser("bob@example.com");
        UUID id = createOrganization(alice, "Acme");
        addMember(id, bob, OrganizationRole.MEMBER);

        update(bob, id, "{\"name\":\"Piraté\"}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_ROLE"));

        read(alice, id).andExpect(jsonPath("$.name").value("Acme"));
    }

    @Test
    void isolation_aNonMemberCannotUpdateAndTheDataStaysIntact() throws Exception {
        User alice = newUser("alice@example.com");
        User mallory = newUser("mallory@example.com");
        UUID id = createOrganization(alice, "Acme");

        // 404 et non 403 : Mallory ne doit même pas apprendre que cette organisation existe
        update(mallory, id, "{\"name\":\"Piraté\"}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORGANIZATION_NOT_FOUND"));

        read(alice, id).andExpect(jsonPath("$.name").value("Acme"));
    }

    @Test
    void rejectsABlankNameOnUpdate() throws Exception {
        User alice = newUser("alice@example.com");
        UUID id = createOrganization(alice, "Acme");

        update(alice, id, "{\"name\":\"   \"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }
}