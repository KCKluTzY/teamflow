package com.teamflow.organization.exception;

public class InsufficientRoleException extends RuntimeException {

    public InsufficientRoleException() {
        super("Insufficient role for this action");
    }
}