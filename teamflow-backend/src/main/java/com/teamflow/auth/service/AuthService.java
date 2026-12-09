package com.teamflow.auth.service;

import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.teamflow.auth.dto.LoginRequest;
import com.teamflow.auth.dto.RegisterRequest;
import com.teamflow.auth.exception.AuthenticationFailedException;
import com.teamflow.auth.exception.EmailAlreadyUsedException;
import com.teamflow.auth.validation.PasswordRules;
import com.teamflow.user.entity.User;
import com.teamflow.user.repository.UserRepository;

@Service
public class AuthService {

    private static final String EMAIL_UNIQUE_CONSTRAINT = "uq_app_user_email";

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;

    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService, RefreshTokenService refreshTokenService){
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.dummyHash = passwordEncoder.encode("timing-equalization-password");
    }

    @Transactional
    public User register(RegisterRequest request) {
        String email = normalize(request.email());
        if ( users.existsByEmail(email)) {
            throw new EmailAlreadyUsedException();
        }

        User user = new User(email, passwordEncoder.encode(request.password()), request.firstName().strip(), request.lastName().strip());
        try{
            return users.saveAndFlush(user);
        }catch ( DataIntegrityViolationException e){
            if (e.getMostSpecificCause().getMessage().contains(EMAIL_UNIQUE_CONSTRAINT)){
                throw new EmailAlreadyUsedException();
            }
            throw e;
        }
    }

    @Transactional
    public LoginResult login(LoginRequest request){
        User user = users.findByEmail(normalize(request.email())).orElse(null);

        String hashToCheck = (user != null) ? user.getPasswordHash() : dummyHash;

        boolean passwordMatches = !PasswordRules.exceedsMaxBytes(request.password()) && passwordEncoder.matches(request.password(), hashToCheck);

        if (user == null || !user.isEnabled() || !passwordMatches) {
            throw new AuthenticationFailedException();
        }

        return new LoginResult(
            jwtService.issueAccessToken(user.getId()), refreshTokenService.startNewFamily(user));
    }

    private static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    public LoginResult refresh(String presentedRefreshToken) {
        RefreshTokenService.RotationResult rotation = refreshTokenService.rotate(presentedRefreshToken);
        return new LoginResult(jwtService.issueAccessToken(rotation.userId()), rotation.refreshToken());
    }

    public void logout(String presentedRefreshToken){
        refreshTokenService.revokeFamilyOf(presentedRefreshToken);
    }
}