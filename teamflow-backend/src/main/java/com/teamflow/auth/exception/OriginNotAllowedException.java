package com.teamflow.auth.exception;

public class OriginNotAllowedException extends RuntimeException {
    
    public OriginNotAllowedException(){
        super("Origin not allowed");
    }
}
