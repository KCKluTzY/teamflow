package com.teamflow.organization.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class OrganizationTests {

    @Test
    void updateChangesOnlyTheProvidedFields() {
        Organization organization = new Organization("Acme", "Ancienne description");

        organization.update("Acme Corp", null);

        assertThat(organization.getName()).isEqualTo("Acme Corp");
        assertThat(organization.getDescription()).isEqualTo("Ancienne description");
    }

    @Test
    void aBlankDescriptionClearsIt() {
        Organization organization = new Organization("Acme", "Ancienne description");

        organization.update(null, "   ");

        assertThat(organization.getName()).isEqualTo("Acme");
        assertThat(organization.getDescription()).isNull();
    }

    @Test
    void updateStripsSurroundingSpaces() {
        Organization organization = new Organization("Acme", null);

        organization.update("  Nouveau nom  ", "  Nouvelle description  ");

        assertThat(organization.getName()).isEqualTo("Nouveau nom");
        assertThat(organization.getDescription()).isEqualTo("Nouvelle description");
    }
}