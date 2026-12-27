package com.recipehub.auth.jwt;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.UUID;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import com.recipehub.auth.user.Role;

public final class TokenIssuer {

    private final AuthJwtProperties properties;
    private final JwtKeyMaterial keyMaterial;
    private final Clock clock;

    public TokenIssuer(AuthJwtProperties properties, JwtKeyMaterial keyMaterial, Clock clock) {
        this.properties = Objects.requireNonNull(properties, "properties");
        this.keyMaterial = Objects.requireNonNull(keyMaterial, "keyMaterial");
        this.clock = Objects.requireNonNull(clock, "clock");
        if (properties.getIssuer() == null || properties.getIssuer().isBlank()) {
            throw new IllegalArgumentException("JWT issuer must be configured");
        }
        if (properties.getAudience() == null || properties.getAudience().isBlank()) {
            throw new IllegalArgumentException("JWT audience must be configured");
        }
        if (properties.getAccessTokenTtl() == null || properties.getAccessTokenTtl().isNegative()
                || properties.getAccessTokenTtl().isZero()) {
            throw new IllegalArgumentException("JWT access token lifetime must be positive");
        }
    }

    public String issue(UUID subject, Collection<Role> roles) {
        Objects.requireNonNull(subject, "subject");
        if (roles == null || roles.isEmpty()) {
            throw new IllegalArgumentException("At least one role is required");
        }
        SortedSet<String> roleNames = new TreeSet<>();
        for (Role role : roles) {
            if (role == null) {
                throw new IllegalArgumentException("Role must not be null");
            }
            roleNames.add(role.name());
        }
        Instant issuedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        Instant expiresAt = issuedAt.plus(properties.getAccessTokenTtl());
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(subject.toString())
                .claim("roles", List.copyOf(roleNames))
                .issuer(properties.getIssuer())
                .audience(properties.getAudience())
                .issueTime(Date.from(issuedAt))
                .expirationTime(Date.from(expiresAt))
                .jwtID(UUID.randomUUID().toString())
                .build();
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                .type(JOSEObjectType.JWT)
                .keyID(keyMaterial.currentKeyId())
                .build();
        SignedJWT jwt = new SignedJWT(header, claims);
        try {
            jwt.sign(new RSASSASigner(keyMaterial.signingKey()));
        } catch (JOSEException exception) {
            throw new IllegalStateException("Unable to sign JWT with configured signing key");
        }
        return jwt.serialize();
    }
}
