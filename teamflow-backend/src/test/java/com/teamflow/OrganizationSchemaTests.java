package com.teamflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Vérifie que la BASE DE DONNÉES garantit elle-même les règles des tables organization et
 * organization_member, indépendamment du code Java : si une règle est cassée, c'est PostgreSQL
 * qui refuse la ligne. Un bug dans un futur service ne pourra donc pas corrompre ces règles.
 *
 * <p>Comme dans RefreshTokenSchemaTests : @Transactional (chaque test est annulé à la fin), et
 * une seule violation par test, en dernière instruction (après une erreur SQL, PostgreSQL
 * abandonne la transaction en cours).
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
public class OrganizationSchemaTests {

    private static final String INSERT_USER = """
            INSERT INTO app_user(email, password_hash, first_name, last_name)
            VALUES (?, ?, ?, ?)
            RETURNING id
            """;

    private static final String INSERT_MEMBER = """
            INSERT INTO organization_member (organization_id, user_id, role)
            VALUES (?, ?, ?)
            """;

    @Autowired
    private JdbcTemplate jdbc;

    private UUID insertUser(String email) {
        return jdbc.queryForObject(INSERT_USER, UUID.class, email, "x".repeat(60), "Alice", "Martin");
    }

    private UUID insertOrganization(String name) {
        return jdbc.queryForObject("INSERT INTO organization (name) VALUES (?) RETURNING id", UUID.class, name);
    }

    @Test
    void insertedOrganizationGetsItsDefaults() {
        UUID id = insertOrganization("Acme");

        var row = jdbc.queryForMap("SELECT description, created_at, updated_at FROM organization WHERE id = ?", id);

        assertThat(row.get("description")).isNull();
        assertThat(row.get("created_at")).isNotNull();
        assertThat(row.get("updated_at")).isNotNull();
    }

    @Test
    void rejectsABlankName() {
        assertThatThrownBy(() -> jdbc.update("INSERT INTO organization (name) VALUES (?)", "   "))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_organization_name_not_blank");
    }

    @Test
    void rejectsAnUnknownRole() {
        UUID organizationId = insertOrganization("Acme");
        UUID userId = insertUser("alice@example.com");

        assertThatThrownBy(() -> jdbc.update(INSERT_MEMBER, organizationId, userId, "SUPERADMIN"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_organization_member_role");
    }

    @Test
    void rejectsTheSameUserTwiceInTheSameOrganization() {
        UUID organizationId = insertOrganization("Acme");
        UUID userId = insertUser("alice@example.com");
        jdbc.update(INSERT_MEMBER, organizationId, userId, "OWNER");

        assertThatThrownBy(() -> jdbc.update(INSERT_MEMBER, organizationId, userId, "MEMBER"))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uq_organization_member");
    }

    @Test
    void aUserCanBelongToSeveralOrganizations() {
        UUID userId = insertUser("alice@example.com");
        jdbc.update(INSERT_MEMBER, insertOrganization("Acme"), userId, "OWNER");
        jdbc.update(INSERT_MEMBER, insertOrganization("Globex"), userId, "MEMBER");

        Integer memberships = jdbc.queryForObject(
                "SELECT count(*) FROM organization_member WHERE user_id = ?", Integer.class, userId);

        assertThat(memberships).isEqualTo(2);
    }

    @Test
    void rejectsAnUnknownOrganization() {
        UUID userId = insertUser("alice@example.com");

        assertThatThrownBy(() -> jdbc.update(INSERT_MEMBER, UUID.randomUUID(), userId, "OWNER"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_organization_member_organization");
    }

    @Test
    void rejectsAnUnknownUser() {
        UUID organizationId = insertOrganization("Acme");

        assertThatThrownBy(() -> jdbc.update(INSERT_MEMBER, organizationId, UUID.randomUUID(), "OWNER"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_organization_member_user");
    }

    @Test
    void deletingAnOrganizationDeletesItsMemberships() {
        UUID organizationId = insertOrganization("Acme");
        jdbc.update(INSERT_MEMBER, organizationId, insertUser("alice@example.com"), "OWNER");

        jdbc.update("DELETE FROM organization WHERE id = ?", organizationId);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM organization_member", Integer.class)).isZero();
    }

    @Test
    void deletingAUserDeletesTheirMembershipsButNotTheOrganization() {
        UUID organizationId = insertOrganization("Acme");
        UUID userId = insertUser("alice@example.com");
        jdbc.update(INSERT_MEMBER, organizationId, userId, "OWNER");

        jdbc.update("DELETE FROM app_user WHERE id = ?", userId);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM organization_member", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM organization", Integer.class)).isEqualTo(1);
    }
}