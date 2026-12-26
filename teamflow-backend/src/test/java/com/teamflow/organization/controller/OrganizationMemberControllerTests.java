package com.teamflow.organization.controller;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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

import com.teamflow.TestcontainersConfiguration;
import com.teamflow.auth.service.JwtService;
import com.teamflow.organization.dto.CreateOrganizationRequest;
import com.teamflow.organization.entity.OrganizationMember;
import com.teamflow.organization.entity.OrganizationRole;
import com.teamflow.organization.repository.OrganizationMemberRepository;
import com.teamflow.organization.repository.OrganizationRepository;
import com.teamflow.organization.service.OrganizationService;
import com.teamflow.user.entity.User;
import com.teamflow.user.repository.UserRepository;

/**
 * ORG_05 à ORG_08 de bout en bout. Les tests "isolation" jouent un attaquant authentifié qui
 * tente d'atteindre ou de modifier les membres d'une organisation qui n'est pas la sienne.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
public class OrganizationMemberControllerTests {
    private static final Instant JOINED = Instant.parse("2026-12-21T10:00:00Z");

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

    private User newUser(String email, String firstName, String lastName) {
        return users.saveAndFlush(new User(email, "x".repeat(60), firstName, lastName));
    }

    private User newUser(String email) {
        return newUser(email, "Alice", "Martin");
    }

    private String bearer(User user) {
        return "Bearer " + jwtService.issueAccessToken(user.getId()).value();
    }

    /** Crée l'organisation par le service : le créateur en devient OWNER. */
    private UUID createOrganization(User owner, String name) {
        return organizationService.create(owner.getId(), new CreateOrganizationRequest(name, null)).id();
    }

    private void join(UUID organizationId, User user, OrganizationRole role) {
        members.saveAndFlush(
                new OrganizationMember(organizations.getReferenceById(organizationId), user, role, JOINED));
    }

    private OrganizationRole roleOf(UUID organizationId, User user) {
        return members.findByOrganizationIdAndUserId(organizationId, user.getId()).orElseThrow().getRole();
    }

    private ResultActions list(User actor, UUID organizationId) throws Exception {
        return mockMvc.perform(get("/api/organizations/" + organizationId + "/members")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor)));
    }

    private ResultActions add(User actor, UUID organizationId, String json) throws Exception {
        return mockMvc.perform(post("/api/organizations/" + organizationId + "/members")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions changeRole(User actor, UUID organizationId, UUID targetUserId, String role)
            throws Exception {
        return mockMvc.perform(patch("/api/organizations/" + organizationId + "/members/" + targetUserId)
                .header(HttpHeaders.AUTHORIZATION, bearer(actor))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"%s\"}".formatted(role)));
    }

    private ResultActions remove(User actor, UUID organizationId, UUID targetUserId) throws Exception {
        return mockMvc.perform(delete("/api/organizations/" + organizationId + "/members/" + targetUserId)
                .header(HttpHeaders.AUTHORIZATION, bearer(actor)));
    }

    @Test
    void listsTheMembersOwnersFirstThenByName() throws Exception {
        User alice = newUser("alice@example.com", "Alice", "Martin");
        User bob = newUser("bob@example.com", "Bob", "Durand");
        User carol = newUser("carol@example.com", "Carol", "Zola");
        User dave = newUser("dave@example.com", "Dave", "Adam");
        UUID id = createOrganization(alice, "Acme");
        join(id, bob, OrganizationRole.ADMIN);
        join(id, carol, OrganizationRole.MEMBER);
        join(id, dave, OrganizationRole.MEMBER);

        list(carol, id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].email").value("alice@example.com"))
                .andExpect(jsonPath("$[0].role").value("OWNER"))
                .andExpect(jsonPath("$[1].email").value("bob@example.com"))
                .andExpect(jsonPath("$[2].email").value("dave@example.com")) // Adam avant Zola
                .andExpect(jsonPath("$[3].email").value("carol@example.com"));
    }

    @Test
    void isolation_aNonMemberCannotListTheMembers() throws Exception {
        User alice = newUser("alice@example.com");
        User mallory = newUser("mallory@example.com");
        UUID id = createOrganization(alice, "Acme");

        list(mallory, id)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORGANIZATION_NOT_FOUND"));
    }

    @Test
    void anOwnerAddsAMemberByEmailIgnoringCase() throws Exception {
        User alice = newUser("alice@example.com");
        User bob = newUser("bob@example.com", "Bob", "Durand");
        UUID id = createOrganization(alice, "Acme");

        add(alice, id, "{\"email\":\"BOB@Example.com\",\"role\":\"MEMBER\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("bob@example.com"))
                .andExpect(jsonPath("$.role").value("MEMBER"));

        assertThat(roleOf(id, bob)).isEqualTo(OrganizationRole.MEMBER);
    }

    @Test
    void anOwnerCanAddAnAdminOrAnotherOwner() throws Exception {
        User alice = newUser("alice@example.com");
        User bob = newUser("bob@example.com");
        User carol = newUser("carol@example.com");
        UUID id = createOrganization(alice, "Acme");

        add(alice, id, "{\"email\":\"bob@example.com\",\"role\":\"ADMIN\"}").andExpect(status().isCreated());
        add(alice, id, "{\"email\":\"carol@example.com\",\"role\":\"OWNER\"}").andExpect(status().isCreated());

        assertThat(roleOf(id, bob)).isEqualTo(OrganizationRole.ADMIN);
        assertThat(roleOf(id, carol)).isEqualTo(OrganizationRole.OWNER);
    }

    @Test
    void anAdminAddsAMemberButCannotAddAnAdmin() throws Exception {
        User alice = newUser("alice@example.com");
        User admin = newUser("admin@example.com");
        User bob = newUser("bob@example.com");
        User carol = newUser("carol@example.com");
        UUID id = createOrganization(alice, "Acme");
        join(id, admin, OrganizationRole.ADMIN);

        add(admin, id, "{\"email\":\"bob@example.com\",\"role\":\"MEMBER\"}").andExpect(status().isCreated());
        add(admin, id, "{\"email\":\"carol@example.com\",\"role\":\"ADMIN\"}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_ROLE"));

        assertThat(members.existsByOrganizationIdAndUserId(id, bob.getId())).isTrue();
        assertThat(members.existsByOrganizationIdAndUserId(id, carol.getId())).isFalse();
    }

    @Test
    void anUnknownEmailIsRefused() throws Exception {
        User alice = newUser("alice@example.com");
        UUID id = createOrganization(alice, "Acme");

        add(alice, id, "{\"email\":\"nobody@example.com\",\"role\":\"MEMBER\"}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
    }

    @Test
    void aUserCannotBeAddedTwice() throws Exception {
        User alice = newUser("alice@example.com");
        User bob = newUser("bob@example.com");
        UUID id = createOrganization(alice, "Acme");
        join(id, bob, OrganizationRole.MEMBER);

        add(alice, id, "{\"email\":\"bob@example.com\",\"role\":\"ADMIN\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_MEMBER"));

        assertThat(roleOf(id, bob)).isEqualTo(OrganizationRole.MEMBER); // le rôle n'a pas bougé
    }

    @Test
    void aPlainMemberCannotAddAnyone() throws Exception {
        User alice = newUser("alice@example.com");
        User bob = newUser("bob@example.com");
        User carol = newUser("carol@example.com");
        UUID id = createOrganization(alice, "Acme");
        join(id, bob, OrganizationRole.MEMBER);

        add(bob, id, "{\"email\":\"carol@example.com\",\"role\":\"MEMBER\"}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_ROLE"));

        assertThat(members.existsByOrganizationIdAndUserId(id, carol.getId())).isFalse();
    }

    @Test
    void isolation_aNonMemberCannotAddAnyone() throws Exception {
        User alice = newUser("alice@example.com");
        User mallory = newUser("mallory@example.com");
        UUID id = createOrganization(alice, "Acme");

        // Mallory essaie de s'ajouter elle-même à l'organisation d'Alice
        add(mallory, id, "{\"email\":\"mallory@example.com\",\"role\":\"OWNER\"}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORGANIZATION_NOT_FOUND"));

        assertThat(members.existsByOrganizationIdAndUserId(id, mallory.getId())).isFalse();
    }

    @Test
    void rejectsAnInvalidAddRequest() throws Exception {
        User alice = newUser("alice@example.com");
        UUID id = createOrganization(alice, "Acme");

        add(alice, id, "{\"email\":\"not-an-email\",\"role\":\"MEMBER\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.email").exists());
        add(alice, id, "{\"email\":\"bob@example.com\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.role").exists());
        add(alice, id, "{\"email\":\"bob@example.com\",\"role\":\"SUPERADMIN\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void anOwnerChangesARole() throws Exception {
        User alice = newUser("alice@example.com");
        User bob = newUser("bob@example.com");
        UUID id = createOrganization(alice, "Acme");
        join(id, bob, OrganizationRole.MEMBER);

        changeRole(alice, id, bob.getId(), "ADMIN")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));

        assertThat(roleOf(id, bob)).isEqualTo(OrganizationRole.ADMIN);
    }

    @Test
    void anAdminCannotChangeAnyRole() throws Exception {
        User alice = newUser("alice@example.com");
        User admin = newUser("admin@example.com");
        User bob = newUser("bob@example.com");
        UUID id = createOrganization(alice, "Acme");
        join(id, admin, OrganizationRole.ADMIN);
        join(id, bob, OrganizationRole.MEMBER);

        // Promouvoir un MEMBER en ADMIN, c'est attribuer le rôle ADMIN : réservé à l'OWNER
        changeRole(admin, id, bob.getId(), "ADMIN")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_ROLE"));
        // Et un ADMIN ne touche pas à un OWNER
        changeRole(admin, id, alice.getId(), "MEMBER").andExpect(status().isForbidden());

        assertThat(roleOf(id, bob)).isEqualTo(OrganizationRole.MEMBER);
        assertThat(roleOf(id, alice)).isEqualTo(OrganizationRole.OWNER);
    }

    @Test
    void theLastOwnerCannotBeDemoted() throws Exception {
        User alice = newUser("alice@example.com");
        UUID id = createOrganization(alice, "Acme");

        changeRole(alice, id, alice.getId(), "ADMIN")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_OWNER_PROTECTED"));

        assertThat(roleOf(id, alice)).isEqualTo(OrganizationRole.OWNER);
    }

    @Test
    void anOwnerCanBeDemotedWhenAnotherOwnerExists() throws Exception {
        User alice = newUser("alice@example.com");
        User bob = newUser("bob@example.com");
        UUID id = createOrganization(alice, "Acme");
        join(id, bob, OrganizationRole.OWNER);

        changeRole(alice, id, alice.getId(), "MEMBER").andExpect(status().isOk());

        assertThat(roleOf(id, alice)).isEqualTo(OrganizationRole.MEMBER);
    }

    @Test
    void isolation_aRoleCannotBeChangedThroughAnotherOrganization() throws Exception {
        User alice = newUser("alice@example.com");
        User bob = newUser("bob@example.com");
        User mallory = newUser("mallory@example.com");
        UUID acme = createOrganization(alice, "Acme");
        UUID malloryOrg = createOrganization(mallory, "Mallory SARL");
        join(acme, bob, OrganizationRole.MEMBER);

        // Mallory (OWNER de SA organisation) vise Bob, qui n'est membre que d'Acme, via son organisation
        changeRole(mallory, malloryOrg, bob.getId(), "ADMIN")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"));
        // Elle vise Acme directement
        changeRole(mallory, acme, bob.getId(), "ADMIN")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORGANIZATION_NOT_FOUND"));

        assertThat(roleOf(acme, bob)).isEqualTo(OrganizationRole.MEMBER);
    }

    @Test
    void anAdminRemovesAMember() throws Exception {
        User alice = newUser("alice@example.com");
        User admin = newUser("admin@example.com");
        User bob = newUser("bob@example.com");
        UUID id = createOrganization(alice, "Acme");
        join(id, admin, OrganizationRole.ADMIN);
        join(id, bob, OrganizationRole.MEMBER);

        remove(admin, id, bob.getId()).andExpect(status().isNoContent());

        assertThat(members.existsByOrganizationIdAndUserId(id, bob.getId())).isFalse();
    }

    @Test
    void anAdminCannotRemoveAnAdminOrAnOwner() throws Exception {
        User alice = newUser("alice@example.com");
        User admin = newUser("admin@example.com");
        User otherAdmin = newUser("other@example.com");
        UUID id = createOrganization(alice, "Acme");
        join(id, admin, OrganizationRole.ADMIN);
        join(id, otherAdmin, OrganizationRole.ADMIN);

        remove(admin, id, otherAdmin.getId())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_ROLE"));
        remove(admin, id, alice.getId()).andExpect(status().isForbidden());

        assertThat(members.existsByOrganizationIdAndUserId(id, otherAdmin.getId())).isTrue();
        assertThat(members.existsByOrganizationIdAndUserId(id, alice.getId())).isTrue();
    }

    @Test
    void anOwnerRemovesAnAdmin() throws Exception {
        User alice = newUser("alice@example.com");
        User admin = newUser("admin@example.com");
        UUID id = createOrganization(alice, "Acme");
        join(id, admin, OrganizationRole.ADMIN);

        remove(alice, id, admin.getId()).andExpect(status().isNoContent());

        assertThat(members.existsByOrganizationIdAndUserId(id, admin.getId())).isFalse();
    }

    @Test
    void theLastOwnerCannotBeRemoved() throws Exception {
        User alice = newUser("alice@example.com");
        UUID id = createOrganization(alice, "Acme");

        remove(alice, id, alice.getId())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_OWNER_PROTECTED"));

        assertThat(roleOf(id, alice)).isEqualTo(OrganizationRole.OWNER);
    }

    @Test
    void removingSomeoneWhoIsNotAMemberGivesA404() throws Exception {
        User alice = newUser("alice@example.com");
        User stranger = newUser("stranger@example.com");
        UUID id = createOrganization(alice, "Acme");

        remove(alice, id, stranger.getId())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"));
    }

    // ORG_08 : la protection ne vise que le DERNIER owner.
    // Avec deux OWNER, en retirer un doit rester possible (branche "count <= 1" à false).
    @Test
    void anOwnerCanBeRemovedWhenAnotherOwnerExists() throws Exception {
        User alice = newUser("alice@example.com");
        User bob = newUser("bob@example.com");
        UUID id = createOrganization(alice, "Acme"); // alice : 1er OWNER
        join(id, bob, OrganizationRole.OWNER);       // bob : 2e OWNER

        remove(alice, id, bob.getId()).andExpect(status().isNoContent());

        // On vérifie l'état en base, pas seulement le code HTTP
        assertThat(members.existsByOrganizationIdAndUserId(id, bob.getId())).isFalse();
        assertThat(roleOf(id, alice)).isEqualTo(OrganizationRole.OWNER);
    }

    // ORG_07 : OWNER -> OWNER n'est pas une rétrogradation.
    // Même le dernier OWNER ne doit pas recevoir de 409 (branche "newRole != OWNER" à false).
    @Test
    void givingTheLastOwnerTheOwnerRoleAgainIsAccepted() throws Exception {
        User alice = newUser("alice@example.com");
        UUID id = createOrganization(alice, "Acme");

        changeRole(alice, id, alice.getId(), "OWNER")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("OWNER"));

        assertThat(roleOf(id, alice)).isEqualTo(OrganizationRole.OWNER);
    }
        // ---------- 3a-4 : quitter et transférer ----------

    private ResultActions leave(User actor, UUID organizationId) throws Exception {
        return mockMvc.perform(post("/api/organizations/" + organizationId + "/leave")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor)));
    }

    private ResultActions transfer(User actor, UUID organizationId, String json) throws Exception {
        return mockMvc.perform(post("/api/organizations/" + organizationId + "/transfer-ownership")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private static String newOwner(User user) {
        return "{\"newOwnerId\":\"%s\"}".formatted(user.getId());
    }

    @Test
    void aPlainMemberCanLeave() throws Exception {
        User alice = newUser("alice@example.com");
        User bob = newUser("bob@example.com");
        UUID id = createOrganization(alice, "Acme");
        join(id, bob, OrganizationRole.MEMBER);

        leave(bob, id).andExpect(status().isNoContent());

        assertThat(members.existsByOrganizationIdAndUserId(id, bob.getId())).isFalse();
    }

    @Test
    void anOwnerCanLeaveWhenAnotherOwnerExists() throws Exception {
        User alice = newUser("alice@example.com");
        User bob = newUser("bob@example.com");
        UUID id = createOrganization(alice, "Acme");
        join(id, bob, OrganizationRole.OWNER);

        leave(alice, id).andExpect(status().isNoContent());

        assertThat(members.existsByOrganizationIdAndUserId(id, alice.getId())).isFalse();
        assertThat(roleOf(id, bob)).isEqualTo(OrganizationRole.OWNER);
    }

    @Test
    void theLastOwnerCannotLeave() throws Exception {
        User alice = newUser("alice@example.com");
        UUID id = createOrganization(alice, "Acme");

        leave(alice, id)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_OWNER_PROTECTED"));

        assertThat(roleOf(id, alice)).isEqualTo(OrganizationRole.OWNER);
    }

    @Test
    void isolation_aNonMemberCannotLeaveOrTransfer() throws Exception {
        User alice = newUser("alice@example.com");
        User mallory = newUser("mallory@example.com");
        UUID id = createOrganization(alice, "Acme");

        leave(mallory, id)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORGANIZATION_NOT_FOUND"));
        transfer(mallory, id, newOwner(mallory))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORGANIZATION_NOT_FOUND"));

        assertThat(roleOf(id, alice)).isEqualTo(OrganizationRole.OWNER);
    }

    @Test
    void anOwnerTransfersOwnership() throws Exception {
        User alice = newUser("alice@example.com");
        User bob = newUser("bob@example.com");
        UUID id = createOrganization(alice, "Acme");
        join(id, bob, OrganizationRole.MEMBER);

        transfer(alice, id, newOwner(bob)).andExpect(status().isNoContent());

        assertThat(roleOf(id, bob)).isEqualTo(OrganizationRole.OWNER);
        assertThat(roleOf(id, alice)).isEqualTo(OrganizationRole.ADMIN);
    }

    @Test
    void anAdminCannotTransferOwnership() throws Exception {
        User alice = newUser("alice@example.com");
        User admin = newUser("admin@example.com");
        UUID id = createOrganization(alice, "Acme");
        join(id, admin, OrganizationRole.ADMIN);

        transfer(admin, id, newOwner(admin))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_ROLE"));

        assertThat(roleOf(id, admin)).isEqualTo(OrganizationRole.ADMIN);
    }

    @Test
    void ownershipCannotBeTransferredToOneself() throws Exception {
        User alice = newUser("alice@example.com");
        UUID id = createOrganization(alice, "Acme");

        transfer(alice, id, newOwner(alice))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SELF_OWNERSHIP_TRANSFER"));

        assertThat(roleOf(id, alice)).isEqualTo(OrganizationRole.OWNER);
    }

    @Test
    void ownershipCannotBeTransferredToANonMember() throws Exception {
        User alice = newUser("alice@example.com");
        User stranger = newUser("stranger@example.com");
        UUID id = createOrganization(alice, "Acme");

        transfer(alice, id, newOwner(stranger))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"));

        assertThat(roleOf(id, alice)).isEqualTo(OrganizationRole.OWNER);
    }

    @Test
    void rejectsATransferWithoutNewOwner() throws Exception {
        User alice = newUser("alice@example.com");
        UUID id = createOrganization(alice, "Acme");

        transfer(alice, id, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.newOwnerId").exists());
    }
}
