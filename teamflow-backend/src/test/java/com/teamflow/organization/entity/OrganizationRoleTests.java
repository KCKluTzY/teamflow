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

    @Test
    void ownerCanManageEveryRole(){
        assertThat(OrganizationRole.OWNER.canManage(OrganizationRole.OWNER)).isTrue();
        assertThat(OrganizationRole.OWNER.canManage(OrganizationRole.ADMIN)).isTrue();
        assertThat(OrganizationRole.OWNER.canManage(OrganizationRole.MEMBER)).isTrue();
    }
    @Test
    void adminCanOnlyManageMembers(){
        assertThat(OrganizationRole.ADMIN.canManage(OrganizationRole.MEMBER)).isTrue();
        assertThat(OrganizationRole.ADMIN.canManage(OrganizationRole.ADMIN)).isFalse();
        assertThat(OrganizationRole.ADMIN.canManage(OrganizationRole.OWNER)).isFalse();
    }

    @Test
    void memberCanManageNobody() {
        assertThat(OrganizationRole.MEMBER.canManage(OrganizationRole.MEMBER)).isFalse();
        assertThat(OrganizationRole.MEMBER.canManage(OrganizationRole.ADMIN)).isFalse();
    }

}