package com.teamflow.organization.dto;

import com.teamflow.organization.entity.OrganizationRole;

import jakarta.validation.constraints.NotNull;

public record ChangeMemberRoleRequest(@NotNull OrganizationRole role) {
}
