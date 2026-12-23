package com.teamflow.organization.entity;

import java.time.Instant;
import java.util.UUID;

import com.teamflow.user.entity.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name ="organization_member")
public class OrganizationMember {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false, updatable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

     @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 10)
    private OrganizationRole role;

    @Column(name = "joined_at", nullable = false, updatable = false)
    private Instant joinedAt;

    protected OrganizationMember() {
    }

    public OrganizationMember(Organization organization, User user, OrganizationRole role, Instant joinedAt) {
        this.organization = organization;
        this.user = user;
        this.role = role;
        this.joinedAt = joinedAt;
    }

    public void changeRole(OrganizationRole newRole) {
        this.role = newRole;
    }

    public UUID getId() {
        return id;
    }

    public Organization getOrganization() {
        return organization;
    }

    public User getUser() {
        return user;
    }

    public OrganizationRole getRole() {
        return role;
    }

    public Instant getJoinedAt() {
        return joinedAt;
    }
    
}
