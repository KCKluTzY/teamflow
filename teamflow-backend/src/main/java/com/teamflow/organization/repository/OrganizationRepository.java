package com.teamflow.organization.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.teamflow.organization.entity.Organization;

public interface OrganizationRepository extends JpaRepository<Organization, UUID> {
}