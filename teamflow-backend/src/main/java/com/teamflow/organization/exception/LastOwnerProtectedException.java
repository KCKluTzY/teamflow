package com.teamflow.organization.exception;

public class LastOwnerProtectedException extends RuntimeException{
    public LastOwnerProtectedException(){
        super("An organization must keep at least one owner");
    }
}
