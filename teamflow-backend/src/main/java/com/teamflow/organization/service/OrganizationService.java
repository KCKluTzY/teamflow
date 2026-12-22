package com.teamflow.organization.service;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.teamflow.organization.dto.CreateOrganizationRequest;
import com.teamflow.organization.dto.OrganizationResponse;
import com.teamflow.organization.dto.UpdateOrganizationRequest;
import com.teamflow.organization.entity.Organization;
import com.teamflow.organization.entity.OrganizationMember;
import com.teamflow.organization.entity.OrganizationRole;
import com.teamflow.organization.repository.OrganizationMemberRepository;
import com.teamflow.organization.repository.OrganizationRepository;
import com.teamflow.user.entity.User;
import com.teamflow.user.service.UserService;

@Service
public class OrganizationService {
    private final OrganizationRepository organizations;
    private final OrganizationMemberRepository members;
    private final UserService userService;
    private final OrganizationAccess access;
    private final Clock clock;

    public OrganizationService(OrganizationRepository organizations, OrganizationMemberRepository members,
            UserService userService, OrganizationAccess access, Clock clock) {
        this.organizations = organizations;
        this.members = members;
        this.userService = userService;
        this.access = access;
        this.clock = clock;
    }

    /** ORG_01 : crée l'organisation ET fait de l'appelant son OWNER, dans une seule transaction (RG-ORG-01). */
    @Transactional
    public OrganizationResponse create(UUID userId, CreateOrganizationRequest request) {
        User creator = userService.getActiveUser(userId);
        Organization organization = organizations.save(new Organization(request.name(), request.description()));
        members.save(new OrganizationMember(organization, creator, OrganizationRole.OWNER, clock.instant()));
        return OrganizationResponse.from(organization, OrganizationRole.OWNER);
    }

    /** ORG_02 : uniquement les organisations dont l'appelant est membre. */
    @Transactional(readOnly = true)
    public List<OrganizationResponse> listMine(UUID userId) {
        return members.findByUserIdOrderByOrganizationNameAsc(userId).stream()
                .map(member -> OrganizationResponse.from(member.getOrganization(), member.getRole()))
                .toList();
    }

    /** ORG_03 : tout membre peut consulter. */
    @Transactional(readOnly = true)
    public OrganizationResponse get(UUID organizationId, UUID userId) {
        OrganizationMember member = access.requireMember(organizationId, userId);
        return OrganizationResponse.from(member.getOrganization(), member.getRole());
    }

    /** ORG_04 : OWNER ou ADMIN. */
    @Transactional
    public OrganizationResponse update(UUID organizationId, UUID userId, UpdateOrganizationRequest request) {
        OrganizationMember member = access.requireRole(organizationId, userId, OrganizationRole.ADMIN);
        Organization organization = member.getOrganization();
        // L'entité est "managée" : Hibernate détecte le changement et envoie l'UPDATE au commit
        organization.update(request.name(), request.description());
        return OrganizationResponse.from(organization, member.getRole());
    }
}
