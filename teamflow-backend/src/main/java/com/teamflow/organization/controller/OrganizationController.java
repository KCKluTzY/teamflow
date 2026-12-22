package com.teamflow.organization.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.teamflow.common.CurrentUser;
import com.teamflow.organization.dto.CreateOrganizationRequest;
import com.teamflow.organization.dto.OrganizationResponse;
import com.teamflow.organization.dto.UpdateOrganizationRequest;
import com.teamflow.organization.service.OrganizationService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/organizations")
public class OrganizationController {

    private final OrganizationService service;

    public OrganizationController(OrganizationService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrganizationResponse create(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateOrganizationRequest request) {
        return service.create(CurrentUser.id(jwt), request);
    }

    @GetMapping
    public List<OrganizationResponse> listMine(@AuthenticationPrincipal Jwt jwt) {
        return service.listMine(CurrentUser.id(jwt));
    }

    @GetMapping("/{id}")
    public OrganizationResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return service.get(id, CurrentUser.id(jwt));
    }

    @PatchMapping("/{id}")
    public OrganizationResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody UpdateOrganizationRequest request) {
        return service.update(id, CurrentUser.id(jwt), request);
    }
}