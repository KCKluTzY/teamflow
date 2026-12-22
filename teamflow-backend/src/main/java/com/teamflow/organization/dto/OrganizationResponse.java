package com.teamflow.organization.dto;

import java.time.Instant;
import java.util.UUID;

import com.teamflow.organization.entity.Organization;
import com.teamflow.organization.entity.OrganizationRole;

/** myRole = le rôle de l'APPELANT dans cette organisation : l'interface s'en sert pour afficher ou masquer des boutons. */
public record OrganizationResponse(UUID id, String name, String description, OrganizationRole myRole,
        Instant createdAt) {

    public static OrganizationResponse from(Organization organization, OrganizationRole myRole) {
        return new OrganizationResponse(organization.getId(), organization.getName(),
                organization.getDescription(), myRole, organization.getCreatedAt());
    }
}