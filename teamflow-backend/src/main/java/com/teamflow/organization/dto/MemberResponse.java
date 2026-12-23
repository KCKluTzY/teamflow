package com.teamflow.organization.dto;

import java.time.Instant;
import java.util.UUID;

import com.teamflow.organization.entity.OrganizationMember;
import com.teamflow.organization.entity.OrganizationRole;
import com.teamflow.user.entity.User;

public record MemberResponse(UUID userId, String email, String firstName, String lastName, OrganizationRole role, Instant joinedAt) {
    
    public static MemberResponse from(OrganizationMember member){
        User user = member.getUser();
        return new MemberResponse(user.getId(), user.getEmail(), user.getFirstName(), user.getLastName(), member.getRole(), member.getJoinedAt());
    }
}
