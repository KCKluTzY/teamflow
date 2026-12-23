package com.teamflow.organization.exception;

public class AlreadyMemberException extends RuntimeException{
    public AlreadyMemberException(){
        super("User is already a member of this organization");
    }
}
