package com.teamflow.organization.service;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.teamflow.organization.entity.OrganizationMember;
import com.teamflow.organization.entity.OrganizationRole;
import com.teamflow.organization.exception.InsufficientRoleException;
import com.teamflow.organization.exception.OrganizationNotFoundException;
import com.teamflow.organization.repository.OrganizationMemberRepository;
import com.teamflow.organization.repository.OrganizationRepository;

/**
 * Le point UNIQUE où l'on décide "cet utilisateur a-t-il le droit ?". Les rôles sont relus en base à
 * chaque requête (jamais mis dans le token) : un changement de rôle ou un retrait prend effet immédiatement.
 *
 * L'ORDRE des vérifications est une règle de sécurité :
 *  1. membre ? sinon 404, identique à "organisation inexistante" (anti-IDOR) ;
 *  2. rôle suffisant ? sinon 403.
 */
@Component
public class OrganizationAccess {

    private final OrganizationMemberRepository members;
    private final OrganizationRepository organizations;

    public OrganizationAccess(OrganizationMemberRepository members, OrganizationRepository organizations) {
        this.members = members;
        this.organizations = organizations;
    }

    public OrganizationMember requireMember(UUID organizationId, UUID userId) {
        return members.findByOrganizationIdAndUserId(organizationId, userId)
                .orElseThrow(OrganizationNotFoundException::new);
    }

    public OrganizationMember requireRole(UUID organizationId, UUID userId, OrganizationRole minimum) {
        OrganizationMember member = requireMember(organizationId, userId);
        if (!member.getRole().isAtLeast(minimum)) {
            throw new InsufficientRoleException();
        }
        return member;
    }

    public OrganizationMember requireRoleLocked(UUID organizationId, UUID userId, OrganizationRole minimum) {
        organizations.findByIdForUpdate(organizationId).orElseThrow(OrganizationNotFoundException::new);
        return requireRole(organizationId, userId, minimum);
    }
}