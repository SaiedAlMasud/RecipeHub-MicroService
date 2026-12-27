package com.recipehub.auth.jwt;

import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import com.recipehub.auth.jwt.JwtValidationException.Reason;
import com.recipehub.auth.user.Role;

public final class TokenVerifier {

    private final AuthJwtProperties properties;
    private final JwtKeySet publicKeys;
    private final Clock clock;

    public TokenVerifier(AuthJwtProperties properties, JwtKeySet publicKeys, Clock clock) {
        this.properties = Objects.requireNonNull(properties, "properties");
        this.publicKeys = Objects.requireNonNull(publicKeys, "publicKeys");
        this.clock = Objects.requireNonNull(clock, "clock");
        if (properties.getIssuer() == null || properties.getIssuer().isBlank()) {
            throw new IllegalArgumentException("JWT issuer must be configured");
        }
        if (properties.getAudience() == null || properties.getAudience().isBlank()) {
            throw new IllegalArgumentException("JWT audience must be configured");
        }
        Duration skew = properties.getClockSkew();
        if (skew == null || skew.isNegative()) {
            throw new IllegalArgumentException("JWT clock skew must not be negative");
        }
    }

    public VerifiedAccessToken verify(String token) {
        if (token == null || token.isBlank()) {
            throw invalid("Missing access token");
        }
        SignedJWT jwt;
        try {
            jwt = SignedJWT.parse(token);
        } catch (ParseException exception) {
            throw invalid("Malformed access token");
        }
        JWSHeader header = jwt.getHeader();
        if (!JWSAlgorithm.RS256.equals(header.getAlgorithm())) {
            throw invalid("Unsupported token algorithm");
        }
        String kid = header.getKeyID();
        if (kid == null || kid.isBlank()) {
            throw invalid("Missing token key id");
        }
        RSAKey publicKey = publicKeys.findPublicKey(kid)
                .orElseThrow(() -> invalid("Unknown token key id"));
        boolean signatureValid;
        try {
            JWSVerifier verifier = new RSASSAVerifier(publicKey);
            signatureValid = jwt.verify(verifier);
        } catch (JOSEException exception) {
            throw invalid("Invalid token signature");
        }
        if (!signatureValid) {
            throw invalid("Invalid token signature");
        }
        JWTClaimsSet claims;
        try {
            claims = jwt.getJWTClaimsSet();
        } catch (ParseException exception) {
            throw invalid("Malformed token claims");
        }
        return validateClaims(claims);
    }

    private VerifiedAccessToken validateClaims(JWTClaimsSet claims) {
        if (!properties.getIssuer().equals(claims.getIssuer())) {
            throw invalid("Invalid token issuer");
        }
        List<String> audience = claims.getAudience();
        if (audience == null || !audience.contains(properties.getAudience())) {
            throw invalid("Invalid token audience");
        }
        Date expiration = claims.getExpirationTime();
        if (expiration == null) {
            throw invalid("Missing token expiry");
        }
        Instant now = clock.instant();
        Duration skew = properties.getClockSkew();
        Instant expiresAt = expiration.toInstant();
        if (now.isAfter(expiresAt.plus(skew))) {
            throw new JwtValidationException(Reason.TOKEN_EXPIRED, "Access token has expired");
        }
        Date notBefore = claims.getNotBeforeTime();
        if (notBefore != null && now.plus(skew).isBefore(notBefore.toInstant())) {
            throw invalid("Access token is not yet valid");
        }
        UUID subject = parseSubject(claims.getSubject());
        Set<Role> roles = parseRoles(claims.getClaim("roles"));
        return new VerifiedAccessToken(subject, roles, expiresAt);
    }

    private UUID parseSubject(String subject) {
        if (subject == null || subject.isBlank()) {
            throw invalid("Missing token subject");
        }
        UUID subjectId;
        try {
            subjectId = UUID.fromString(subject);
        } catch (IllegalArgumentException exception) {
            throw invalid("Invalid token subject");
        }
        if (!subjectId.toString().equalsIgnoreCase(subject)) {
            throw invalid("Invalid token subject");
        }
        return subjectId;
    }

    private Set<Role> parseRoles(Object rolesClaim) {
        if (!(rolesClaim instanceof List<?> roleList) || roleList.isEmpty()) {
            throw invalid("Invalid token roles");
        }
        Set<Role> roles = EnumSet.noneOf(Role.class);
        for (Object value : roleList) {
            if (!(value instanceof String roleName)) {
                throw invalid("Invalid token roles");
            }
            Role role;
            try {
                role = Role.valueOf(roleName);
            } catch (IllegalArgumentException exception) {
                throw invalid("Unknown token role");
            }
            if (!roles.add(role)) {
                throw invalid("Duplicate token role");
            }
        }
        return roles;
    }

    private static JwtValidationException invalid(String message) {
        return new JwtValidationException(Reason.INVALID_TOKEN, message);
    }
}
