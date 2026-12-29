package com.recipehub.auth.token;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Objects;

import com.recipehub.auth.user.User;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RefreshTokenService {

    private static final int TOKEN_BYTES = 32;

    private final RefreshTokenFamilyRepository familyRepository;
    private final RefreshTokenRepository tokenRepository;
    private final AuthRefreshProperties properties;
    private final SecureRandom secureRandom = new SecureRandom();

    public RefreshTokenService(
            RefreshTokenFamilyRepository familyRepository,
            RefreshTokenRepository tokenRepository,
            AuthRefreshProperties properties) {
        this.familyRepository = familyRepository;
        this.tokenRepository = tokenRepository;
        this.properties = properties;
        requirePositive(properties.getTokenTtl(), "Refresh token lifetime");
        requirePositive(properties.getFamilyTtl(), "Refresh family lifetime");
    }

    @Transactional
    public IssuedRefreshToken createFamily(User user, Instant now) {
        Objects.requireNonNull(user, "user");
        Objects.requireNonNull(now, "now");
        Instant familyExpiresAt = now.plus(properties.getFamilyTtl());
        RefreshTokenFamily family = familyRepository.saveAndFlush(
                new RefreshTokenFamily(user, familyExpiresAt));
        return issueToken(family, now);
    }

    public IssuedRefreshToken issueToken(RefreshTokenFamily family, Instant now) {
        Objects.requireNonNull(family, "family");
        Objects.requireNonNull(now, "now");
        String rawToken = generateToken();
        Instant tokenExpiresAt = now.plus(properties.getTokenTtl());
        if (tokenExpiresAt.isAfter(family.getExpiresAt())) {
            tokenExpiresAt = family.getExpiresAt();
        }
        RefreshToken token = tokenRepository.saveAndFlush(new RefreshToken(
                family,
                RefreshTokenHashing.sha256Hex(rawToken),
                tokenExpiresAt));
        return new IssuedRefreshToken(token.getId(), rawToken, tokenExpiresAt);
    }

    private String generateToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static void requirePositive(Duration duration, String name) {
        if (duration == null || duration.isZero() || duration.isNegative()) {
            throw new IllegalStateException(name + " must be positive");
        }
    }
}
