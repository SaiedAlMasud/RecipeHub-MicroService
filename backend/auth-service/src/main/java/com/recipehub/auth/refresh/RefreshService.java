package com.recipehub.auth.refresh;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.recipehub.auth.jwt.AuthJwtProperties;
import com.recipehub.auth.jwt.TokenIssuer;
import com.recipehub.auth.registration.AuthResponse;
import com.recipehub.auth.registration.UserProfileResponse;
import com.recipehub.auth.token.AuthRefreshProperties;
import com.recipehub.auth.token.RefreshToken;
import com.recipehub.auth.token.RefreshTokenFamily;
import com.recipehub.auth.token.RefreshTokenFamilyRepository;
import com.recipehub.auth.token.RefreshTokenHashing;
import com.recipehub.auth.token.RefreshTokenRepository;
import com.recipehub.auth.user.Role;
import com.recipehub.auth.user.User;
import com.recipehub.auth.user.UserRole;
import com.recipehub.auth.user.UserRoleRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RefreshService {

    private static final int TOKEN_BYTES = 32;
    static final Duration CONCURRENT_GRACE = Duration.ofSeconds(10);

    private final RefreshTokenRepository tokenRepository;
    private final RefreshTokenFamilyRepository familyRepository;
    private final UserRoleRepository userRoleRepository;
    private final TokenIssuer tokenIssuer;
    private final AuthJwtProperties jwtProperties;
    private final AuthRefreshProperties refreshProperties;
    private final SecureRandom secureRandom = new SecureRandom();

    public RefreshService(
            RefreshTokenRepository tokenRepository,
            RefreshTokenFamilyRepository familyRepository,
            UserRoleRepository userRoleRepository,
            TokenIssuer tokenIssuer,
            AuthJwtProperties jwtProperties,
            AuthRefreshProperties refreshProperties) {
        this.tokenRepository = tokenRepository;
        this.familyRepository = familyRepository;
        this.userRoleRepository = userRoleRepository;
        this.tokenIssuer = tokenIssuer;
        this.jwtProperties = jwtProperties;
        this.refreshProperties = refreshProperties;
    }

    @Transactional
    public RefreshResult refresh(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return RefreshResult.invalid();
        }
        String tokenHash = RefreshTokenHashing.sha256Hex(rawToken);
        Optional<UUID> familyId = tokenRepository.findFamilyIdByTokenHash(tokenHash);
        if (familyId.isEmpty()) {
            return RefreshResult.invalid();
        }

        RefreshTokenFamily family = familyRepository
                .findByIdForUpdate(familyId.get())
                .orElse(null);
        if (family == null) {
            return RefreshResult.invalid();
        }
        RefreshToken token = tokenRepository.findByTokenHash(tokenHash).orElse(null);
        if (token == null || !token.getFamily().getId().equals(family.getId())) {
            return RefreshResult.invalid();
        }

        Instant now = Instant.now();
        if (family.getRevokedAt() != null) {
            return RefreshResult.reused();
        }
        if (token.getRevokedAt() != null) {
            if (isImmediatePredecessorWithinGrace(token, family, now)) {
                return RefreshResult.conflict();
            }
            family.revoke(now);
            familyRepository.saveAndFlush(family);
            return RefreshResult.reused();
        }
        if (!now.isBefore(token.getExpiresAt()) || !now.isBefore(family.getExpiresAt())) {
            return RefreshResult.invalid();
        }
        User user = family.getUser();
        if (!user.isEnabled()) {
            return RefreshResult.invalid();
        }

        Instant successorExpiresAt = now.plus(refreshProperties.getTokenTtl());
        if (successorExpiresAt.isAfter(family.getExpiresAt())) {
            successorExpiresAt = family.getExpiresAt();
        }
        String successorRawToken = generateToken();
        RefreshToken successor = tokenRepository.saveAndFlush(new RefreshToken(
                family,
                RefreshTokenHashing.sha256Hex(successorRawToken),
                successorExpiresAt));
        token.markRotated(now, successor.getId());
        tokenRepository.saveAndFlush(token);

        List<Role> roles = userRoleRepository.findByUser_Id(user.getId()).stream()
                .map(UserRole::getId)
                .map(userRoleId -> userRoleId.getRole())
                .sorted()
                .toList();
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
        long maxAgeSeconds = Math.max(
                0,
                Duration.between(now, successorExpiresAt).toSeconds());
        return RefreshResult.success(response, successorRawToken, maxAgeSeconds);
    }

    private boolean isImmediatePredecessorWithinGrace(
            RefreshToken token,
            RefreshTokenFamily family,
            Instant now) {
        UUID successorId = token.getReplacedById();
        if (successorId == null) {
            return false;
        }
        RefreshToken successor = tokenRepository.findById(successorId).orElse(null);
        if (successor == null
                || successor.getRevokedAt() != null
                || !successor.getFamily().getId().equals(family.getId())) {
            return false;
        }
        Instant revokedAt = token.getRevokedAt();
        return revokedAt != null && !now.isAfter(revokedAt.plus(CONCURRENT_GRACE));
    }

    private String generateToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
