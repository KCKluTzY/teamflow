package com.teamflow.user.service;

import java.util.UUID;

import org.springframework.stereotype.Service;

import com.teamflow.auth.exception.AuthenticationFailedException;
import com.teamflow.user.entity.User;
import com.teamflow.user.repository.UserRepository;

@Service
public class UserService {
    private final UserRepository users;

    public UserService(UserRepository users) {
        this.users = users;
    }

    public User getActiveUser(UUID id) {
        return users.findById(id)
                .filter(User::isEnabled)
                .orElseThrow(AuthenticationFailedException::new);
    }
}
