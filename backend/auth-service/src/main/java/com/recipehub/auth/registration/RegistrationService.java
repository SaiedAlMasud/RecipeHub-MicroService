package com.recipehub.auth.registration;

import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import com.recipehub.auth.jwt.AuthJwtProperties;
import com.recipehub.auth.jwt.TokenIssuer;
import com.recipehub.auth.token.IssuedRefreshToken;
import com.recipehub.auth.token.RefreshTokenService;
import com.recipehub.auth.user.Role;
import com.recipehub.auth.user.User;
import com.recipehub.auth.user.UserRepository;
import com.recipehub.auth.user.UserRole;
import com.recipehub.auth.user.UserRoleRepository;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RegistrationService {

    private static final String EMAIL_UNIQUE_CONSTRAINT = "uq_users_email";

    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final RefreshTokenService refreshTokenService;
    private final PasswordEncoder passwordEncoder;
    private final TokenIssuer tokenIssuer;
    private final AuthJwtProperties jwtProperties;

    public RegistrationService(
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
    }

    @Transactional
    public RegistrationResult register(RegisterRequest request) {
        Objects.requireNonNull(request, "request");
        String email = request.email();
        if (userRepository.existsByEmail(email)) {
            throw new DuplicateEmailException();
        }
        String passwordHash = passwordEncoder.encode(request.password());
        User user = new User(email, passwordHash, request.displayName(), request.avatarUrl());
        try {
            user = userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException exception) {
            if (isDuplicateEmail(exception)) {
                throw new DuplicateEmailException();
            }
            throw exception;
        }
        userRoleRepository.save(new UserRole(user, Role.ROLE_USER));
        Instant now = Instant.now();
        IssuedRefreshToken issuedRefreshToken = refreshTokenService.createFamily(user, now);
        long maxAgeSeconds = Math.max(
                0,
                Duration.between(now, issuedRefreshToken.expiresAt()).toSeconds());
        String accessToken = tokenIssuer.issue(user.getId(), List.of(Role.ROLE_USER));
        UserProfileResponse profile = new UserProfileResponse(
                user.getId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getAvatarUrl(),
                List.of(Role.ROLE_USER.name()),
                user.getCreatedAt());
        AuthResponse response = new AuthResponse(
                accessToken,
                "Bearer",
                jwtProperties.getAccessTokenTtl().toSeconds(),
                profile);
        return new RegistrationResult(response, issuedRefreshToken.rawToken(), maxAgeSeconds);
    }

    private boolean isDuplicateEmail(DataIntegrityViolationException exception) {
        Throwable current = exception;
        while (current != null) {
            if (current instanceof ConstraintViolationException constraintViolation
                    && EMAIL_UNIQUE_CONSTRAINT.equalsIgnoreCase(
                            constraintViolation.getConstraintName())) {
                return true;
            }
            if (current instanceof SQLException sqlException
                    && "23505".equals(sqlException.getSQLState())
                    && containsEmailConstraint(sqlException.getMessage())) {
                return true;
            }
            current = current.getCause();
        }
        return containsEmailConstraint(exception.getMessage())
                || (exception.getMostSpecificCause() != null
                        && containsEmailConstraint(
                                exception.getMostSpecificCause().getMessage()));
    }

    private boolean containsEmailConstraint(String message) {
        return message != null
                && message.toLowerCase(Locale.ROOT).contains(EMAIL_UNIQUE_CONSTRAINT);
    }
}
