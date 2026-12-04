package com.teamflow.user.dto;

import java.util.UUID;

import com.teamflow.user.entity.User;

public record UserResponse(UUID id, String email, String firstName, String lastName) {

    public static UserResponse from (User user){
        return new UserResponse(user.getId(), user.getEmail(), user.getFirstName(), user.getLastName());
    }
}
