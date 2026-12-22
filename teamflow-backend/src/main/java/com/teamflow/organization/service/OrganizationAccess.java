package com.teamflow.organization.service;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.teamflow.organization.entity.OrganizationMember;
import com.teamflow.organization.entity.OrganizationRole;
import com.teamflow.organization.exception.InsufficientRoleException;
import com.teamflow.organization.exception.OrganizationNotFoundException;
import com.teamflow.organization.repository.OrganizationMemberRepository;

@Component
public class OrganizationAccess {

    private final OrganizationMemberRepository members;

    public OrganizationAccess(OrganizationMemberRepository members) {
        this.members = members;
    }

    /** Renvoie l'appartenance de l'utilisateur, ou 404 s'il n'est pas membre (ou si l'organisation n'existe pas). */
    public OrganizationMember requireMember(UUID organizationId, UUID userId) {
        return members.findByOrganizationIdAndUserId(organizationId, userId)
                .orElseThrow(OrganizationNotFoundException::new);
    }

    /** Comme requireMember, et exige en plus un rôle au moins égal à "minimum" (sinon 403). */
    public OrganizationMember requireRole(UUID organizationId, UUID userId, OrganizationRole minimum) {
        OrganizationMember member = requireMember(organizationId, userId);
        if (!member.getRole().isAtLeast(minimum)) {
            throw new InsufficientRoleException();
        }
        return member;
    }
}