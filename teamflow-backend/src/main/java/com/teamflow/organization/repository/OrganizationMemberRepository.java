package com.teamflow.organization.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.teamflow.organization.entity.OrganizationMember;
import com.teamflow.organization.entity.OrganizationRole;

public interface OrganizationMemberRepository extends JpaRepository<OrganizationMember, UUID> {

    Optional<OrganizationMember> findByOrganizationIdAndUserId(UUID organizationId, UUID userId);

    boolean existsByOrganizationIdAndUserId(UUID organizationId, UUID userId);

    @EntityGraph(attributePaths = "organization")
    List<OrganizationMember> findByUserIdOrderByOrganizationNameAsc(UUID userId);

    /** Sert à la règle "au moins un OWNER par organisation" (RG-ORG-04). */
    long countByOrganizationIdAndRole(UUID organizationId, OrganizationRole role);

    @EntityGraph(attributePaths = "user")
    List<OrganizationMember> findByOrganizationId(UUID organizationId);
}