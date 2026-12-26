package com.teamflow.organization.exception;

public class SelfOwnershipTransferException extends RuntimeException {

    public SelfOwnershipTransferException() {
        super("Impossible de se transférer la propriété à soi-même");
    }
}