package com.teamflow;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.teamflow.organization.entity.Organization;
import com.teamflow.organization.entity.OrganizationMember;
import com.teamflow.organization.entity.OrganizationRole;
import com.teamflow.organization.repository.OrganizationMemberRepository;
import com.teamflow.organization.repository.OrganizationRepository;
import com.teamflow.user.entity.User;
import com.teamflow.user.repository.UserRepository;

import jakarta.persistence.EntityManager;

/**
 * Vérifie que les ENTITÉS Java et leurs dépôts fonctionnent avec le schéma réel. Complète
 * OrganizationSchemaTests : ici on teste le chemin que le code de l'application empruntera
 * (objets Java, puis Hibernate, puis PostgreSQL).
 *
 * <p>Plusieurs tests ont une portée de SÉCURITÉ : ils vérifient qu'un utilisateur qui n'est pas
 * membre d'une organisation n'en trouve aucune trace dans les requêtes. Les services de 3a-2 et
 * 3a-3 s'appuieront sur ce comportement pour répondre 404 aux non-membres.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
public class OrganizationPersistenceTests {

    private static final Instant JOINED = Instant.parse("2026-12-18T10:00:00Z");

    @Autowired
    private UserRepository users;

    @Autowired
    private OrganizationRepository organizations;

    @Autowired
    private OrganizationMemberRepository members;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbc;

    private User newUser(String email) {
        return users.saveAndFlush(new User(email, "x".repeat(60), "Alice", "Martin"));
    }

    private Organization newOrganization(String name) {
        return organizations.saveAndFlush(new Organization(name, null));
    }

    private void join(Organization organization, User user, OrganizationRole role) {
        members.saveAndFlush(new OrganizationMember(organization, user, role, JOINED));
    }

    /**
     * Force Hibernate à relire la base : sans ça, il renverrait les objets qu'il a déjà en mémoire
     * et une erreur de mapping passerait inaperçue.
     */
    private void forgetEverything() {
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void savesAnOrganizationWithNormalizedTextAndTimestamps() {
        Organization saved = organizations.saveAndFlush(new Organization("  Acme  ", "   "));

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getName()).isEqualTo("Acme");
        assertThat(saved.getDescription()).isNull(); // une description vide devient "pas de description"
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isEqualTo(saved.getCreatedAt());
    }

    @Test
    void storesTheRoleAsReadableText() {
        Organization acme = newOrganization("Acme");
        OrganizationMember saved = members.saveAndFlush(
                new OrganizationMember(acme, newUser("alice@example.com"), OrganizationRole.OWNER, JOINED));

        String stored = jdbc.queryForObject(
                "SELECT role FROM organization_member WHERE id = ?", String.class, saved.getId());

        assertThat(stored).isEqualTo("OWNER");
    }

    @Test
    void findsTheMembershipOfAUserInAnOrganization() {
        Organization acme = newOrganization("Acme");
        User alice = newUser("alice@example.com");
        join(acme, alice, OrganizationRole.ADMIN);
        forgetEverything();

        var found = members.findByOrganizationIdAndUserId(acme.getId(), alice.getId());

        assertThat(found).isPresent();
        assertThat(found.get().getRole()).isEqualTo(OrganizationRole.ADMIN);
        assertThat(found.get().getJoinedAt()).isEqualTo(JOINED);
        assertThat(members.existsByOrganizationIdAndUserId(acme.getId(), alice.getId())).isTrue();
    }

    @Test
    void aNonMemberHasNoMembershipInTheOrganization() {
        Organization acme = newOrganization("Acme");
        join(acme, newUser("alice@example.com"), OrganizationRole.OWNER);
        User bob = newUser("bob@example.com"); // existe, mais n'appartient à aucune organisation
        forgetEverything();

        assertThat(members.findByOrganizationIdAndUserId(acme.getId(), bob.getId())).isEmpty();
        assertThat(members.existsByOrganizationIdAndUserId(acme.getId(), bob.getId())).isFalse();
    }

    @Test
    void listsOnlyTheOrganizationsOfTheUserSortedByName() {
        User alice = newUser("alice@example.com");
        User bob = newUser("bob@example.com");
        Organization zeta = newOrganization("Zeta");
        Organization acme = newOrganization("Acme");
        Organization secret = newOrganization("Secret");
        join(zeta, alice, OrganizationRole.MEMBER);
        join(acme, alice, OrganizationRole.OWNER);
        join(secret, bob, OrganizationRole.OWNER); // l'organisation de Bob ne doit jamais apparaître chez Alice
        forgetEverything();

        var aliceOrganizations = members.findByUserIdOrderByOrganizationNameAsc(alice.getId());

        assertThat(aliceOrganizations)
                .extracting(member -> member.getOrganization().getName())
                .containsExactly("Acme", "Zeta");
    }

    @Test
    void countsTheOwnersOfAnOrganization() {
        Organization acme = newOrganization("Acme");
        join(acme, newUser("alice@example.com"), OrganizationRole.OWNER);
        join(acme, newUser("bob@example.com"), OrganizationRole.OWNER);
        join(acme, newUser("carol@example.com"), OrganizationRole.MEMBER);
        forgetEverything();

        assertThat(members.countByOrganizationIdAndRole(acme.getId(), OrganizationRole.OWNER)).isEqualTo(2);
        assertThat(members.countByOrganizationIdAndRole(acme.getId(), OrganizationRole.ADMIN)).isZero();
    }
}