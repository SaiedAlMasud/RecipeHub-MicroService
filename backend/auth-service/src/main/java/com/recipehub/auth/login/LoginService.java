package com.recipehub.auth.login;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.recipehub.auth.jwt.AuthJwtProperties;
import com.recipehub.auth.jwt.TokenIssuer;
import com.recipehub.auth.registration.AuthResponse;
import com.recipehub.auth.registration.UserProfileResponse;
import com.recipehub.auth.token.IssuedRefreshToken;
import com.recipehub.auth.token.RefreshTokenService;
import com.recipehub.auth.user.Role;
import com.recipehub.auth.user.User;
import com.recipehub.auth.user.UserRepository;
import com.recipehub.auth.user.UserRole;
import com.recipehub.auth.user.UserRoleRepository;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LoginService {

    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final RefreshTokenService refreshTokenService;
    private final PasswordEncoder passwordEncoder;
    private final TokenIssuer tokenIssuer;
    private final AuthJwtProperties jwtProperties;
    private final String dummyPasswordHash;

    public LoginService(
            UserRepository userRepository,
            UserRoleRepository userRoleRepository,
            RefreshTokenService refreshTokenService,
            PasswordEncoder passwordEncoder,
            TokenIssuer tokenIssuer,
            AuthJwtProperties jwtProperties) {
        this.userRepository = userRepository;
        this.userRoleRepository = userRoleRepository;
        this.refreshTokenService = refreshTokenService;
        this.passwordEncoder = passwordEncoder;
        this.tokenIssuer = tokenIssuer;
        this.jwtProperties = jwtProperties;
        this.dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public LoginResult login(LoginRequest request) {
        Objects.requireNonNull(request, "request");
        User user = userRepository.findByEmail(request.email()).orElse(null);
        String storedHash = user == null ? dummyPasswordHash : user.getPasswordHash();
        boolean passwordMatches = passwordEncoder.matches(request.password(), storedHash);
        if (user == null || !user.isEnabled() || !passwordMatches) {
            throw new InvalidCredentialsException();
        }

        Instant now = Instant.now();
        user.markLoggedIn(now);
        if (passwordEncoder.upgradeEncoding(storedHash)) {
            user.updatePasswordHash(passwordEncoder.encode(request.password()), now);
        }

        List<Role> roles = userRoleRepository.findByUser_Id(user.getId()).stream()
                .map(UserRole::getId)
                .map(userRoleId -> userRoleId.getRole())
                .sorted()
                .toList();
        IssuedRefreshToken issuedRefreshToken = refreshTokenService.createFamily(user, now);
        long maxAgeSeconds = Math.max(
                0,
                Duration.between(now, issuedRefreshToken.expiresAt()).toSeconds());
        String accessToken = tokenIssuer.issue(user.getId(), roles);
        UserProfileResponse profile = new UserProfileResponse(
                user.getId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getAvatarUrl(),
                roles.stream().map(Role::name).toList(),
                user.getCreatedAt());
        AuthResponse response = new AuthResponse(
                accessToken,
                "Bearer",
                jwtProperties.getAccessTokenTtl().toSeconds(),
                profile);
        return new LoginResult(response, issuedRefreshToken.rawToken(), maxAgeSeconds);
    }
}
