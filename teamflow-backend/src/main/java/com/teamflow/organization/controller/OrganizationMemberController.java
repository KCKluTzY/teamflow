package com.teamflow.organization.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.teamflow.common.CurrentUser;
import com.teamflow.organization.dto.AddMemberRequest;
import com.teamflow.organization.dto.ChangeMemberRoleRequest;
import com.teamflow.organization.dto.MemberResponse;
import com.teamflow.organization.dto.TransferOwnershipRequest;
import com.teamflow.organization.service.OrganizationMemberService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/organizations/{organizationId}")
public class OrganizationMemberController {

    private final OrganizationMemberService service;

    public OrganizationMemberController(OrganizationMemberService service) {
        this.service = service;
    }

    @GetMapping("/members")
    public List<MemberResponse> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID organizationId) {
        return service.list(organizationId, CurrentUser.id(jwt));
    }

    @PostMapping("/members")
    @ResponseStatus(HttpStatus.CREATED)
    public MemberResponse add(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID organizationId,
            @Valid @RequestBody AddMemberRequest request) {
        return service.add(organizationId, CurrentUser.id(jwt), request);
    }

    @PatchMapping("/members/{userId}")
    public MemberResponse changeRole(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID organizationId,
            @PathVariable UUID userId, @Valid @RequestBody ChangeMemberRoleRequest request) {
        return service.changeRole(organizationId, CurrentUser.id(jwt), userId, request);
    }

    @DeleteMapping("/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID organizationId,
            @PathVariable UUID userId) {
        service.remove(organizationId, CurrentUser.id(jwt), userId);
    }

    // POST /api/organizations/{organizationId}/leave
    @PostMapping("/leave")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leave(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID organizationId) {
        service.leave(organizationId, CurrentUser.id(jwt));
    }

    // POST /api/organizations/{organizationId}/transfer-ownership
    @PostMapping("/transfer-ownership")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void transferOwnership(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID organizationId,
            @Valid @RequestBody TransferOwnershipRequest request) {
        service.transferOwnership(organizationId, CurrentUser.id(jwt), request);
    }
}