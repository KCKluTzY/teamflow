package com.teamflow.auth.dto;

import com.teamflow.auth.validation.PasswordRules;
import com.teamflow.auth.validation.Utf8MaxBytes;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest (
    @NotBlank @Email @Size(max = 255) String email,
    @NotBlank @Size(min = PasswordRules.MIN_LENGTH) @Utf8MaxBytes(PasswordRules.MAX_BYTES) String password,
    @NotBlank @Size(max = 100) String firstName,
    @NotBlank @Size(max = 100) String lastName){
        
        @Override public String toString() {
            return "registerrequest[email=" + email + ", firstName=" + firstName + ", lastName=" + lastName + ", password=***]";
        }
}
