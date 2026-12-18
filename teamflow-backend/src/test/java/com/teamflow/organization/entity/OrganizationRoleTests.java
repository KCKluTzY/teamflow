package com.teamflow.organization.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class OrganizationRoleTests {

    @Test
    void ownerIsAtLeastEveryRole() {
        assertThat(OrganizationRole.OWNER.isAtLeast(OrganizationRole.OWNER)).isTrue();
        assertThat(OrganizationRole.OWNER.isAtLeast(OrganizationRole.ADMIN)).isTrue();
        assertThat(OrganizationRole.OWNER.isAtLeast(OrganizationRole.MEMBER)).isTrue();
    }

    @Test
    void adminIsAtLeastAdminAndMemberButNotOwner() {
        assertThat(OrganizationRole.ADMIN.isAtLeast(OrganizationRole.OWNER)).isFalse();
        assertThat(OrganizationRole.ADMIN.isAtLeast(OrganizationRole.ADMIN)).isTrue();
        assertThat(OrganizationRole.ADMIN.isAtLeast(OrganizationRole.MEMBER)).isTrue();
    }

    @Test
    void memberIsOnlyAtLeastMember() {
        assertThat(OrganizationRole.MEMBER.isAtLeast(OrganizationRole.OWNER)).isFalse();
        assertThat(OrganizationRole.MEMBER.isAtLeast(OrganizationRole.ADMIN)).isFalse();
        assertThat(OrganizationRole.MEMBER.isAtLeast(OrganizationRole.MEMBER)).isTrue();
    }
}