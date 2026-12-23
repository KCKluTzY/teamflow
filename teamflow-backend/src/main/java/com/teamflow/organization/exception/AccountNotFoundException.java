package com.teamflow.organization.exception;

public class AccountNotFoundException extends RuntimeException{
    public AccountNotFoundException(){
        super("No active account with tis email");
    }
}
