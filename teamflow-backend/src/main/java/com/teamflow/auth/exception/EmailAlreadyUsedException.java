package com.teamflow.auth.exception;

public class EmailAlreadyUsedException extends RuntimeException {
    
    public EmailAlreadyUsedException(){
        super("Email already used");
    }
}
