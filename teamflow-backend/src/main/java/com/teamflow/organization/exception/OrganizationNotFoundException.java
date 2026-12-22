package com.teamflow.organization.exception;

public class OrganizationNotFoundException extends RuntimeException {
    public OrganizationNotFoundException() {
        super(" organization not found");
    }
}
