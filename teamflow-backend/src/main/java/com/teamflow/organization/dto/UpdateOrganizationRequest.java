package com.teamflow.organization.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateOrganizationRequest (
    @Size(max = 100) @Pattern(regexp = "(?s).*\\S.*", message = "must not be blank") String name,
    @Size(max = 1000) String description){
    
}
