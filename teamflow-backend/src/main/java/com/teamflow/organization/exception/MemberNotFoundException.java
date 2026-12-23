package com.teamflow.organization.exception;

public class MemberNotFoundException extends RuntimeException {
    public MemberNotFoundException(){
        super("Member not found in this organization");
    }
}
