package com.recipehub.auth.logout;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.recipehub.auth.token.RefreshToken;
import com.recipehub.auth.token.RefreshTokenFamily;
import com.recipehub.auth.token.RefreshTokenFamilyRepository;
import com.recipehub.auth.token.RefreshTokenHashing;
import com.recipehub.auth.token.RefreshTokenRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LogoutService {

    private final RefreshTokenRepository tokenRepository;
    private final RefreshTokenFamilyRepository familyRepository;

    public LogoutService(
            RefreshTokenRepository tokenRepository,
            RefreshTokenFamilyRepository familyRepository) {
        this.tokenRepository = tokenRepository;
        this.familyRepository = familyRepository;
    }

    @Transactional
    public void logout(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        String tokenHash = RefreshTokenHashing.sha256Hex(rawToken);
        Optional<UUID> familyId = tokenRepository.findFamilyIdByTokenHash(tokenHash);
        if (familyId.isEmpty()) {
            return;
        }
        RefreshTokenFamily family = familyRepository
                .findByIdForUpdate(familyId.get())
                .orElse(null);
        if (family == null) {
            return;
        }
        RefreshToken token = tokenRepository.findByTokenHash(tokenHash).orElse(null);
        if (token == null || !token.getFamily().getId().equals(family.getId())) {
            return;
        }

        Instant now = Instant.now();
        if (family.getRevokedAt() != null
                || !now.isBefore(family.getExpiresAt())
                || token.getRevokedAt() != null
                || !now.isBefore(token.getExpiresAt())) {
            return;
        }
        token.revoke(now);
        tokenRepository.saveAndFlush(token);
    }

    @Transactional
    public void logoutAll(UUID userId) {
        Objects.requireNonNull(userId, "userId");
        List<RefreshTokenFamily> families = familyRepository.findByUserIdForUpdate(userId);
        Instant now = Instant.now();
        for (RefreshTokenFamily family : families) {
            family.revoke(now);
        }
        familyRepository.saveAllAndFlush(families);
    }
}
