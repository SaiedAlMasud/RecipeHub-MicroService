package com.recipehub.auth.jwt;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.KeySourceException;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.JWSKeySelector;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;

import com.recipehub.auth.user.Role;

import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtAudienceValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.security.Key;
import java.util.Objects;

public final class JwtDecoderFactory {

    private static final OAuth2Error INVALID_TOKEN_ERROR = new OAuth2Error(
            "invalid_token", "Invalid access token", "https://tools.ietf.org/html/rfc6750#section-3.1");

    private JwtDecoderFactory() {
    }

    public static JwtDecoder create(
            AuthJwtProperties properties,
            JwtKeySet publicKeys,
            Clock clock) {
        Objects.requireNonNull(properties, "properties");
        Objects.requireNonNull(publicKeys, "publicKeys");
        Objects.requireNonNull(clock, "clock");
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

        JWKSource<SecurityContext> jwkSource =
                new ImmutableJWKSet<>(publicKeys.toPublicJwkSet());
        JWSVerificationKeySelector<SecurityContext> keySelector =
                new JWSVerificationKeySelector<>(Set.of(JWSAlgorithm.RS256), jwkSource);

        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSource(jwkSource)
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .jwtProcessorCustomizer(processor ->
                        processor.setJWSKeySelector(new RequiredKeyIdJwsKeySelector(keySelector)))
                .build();

        JwtTimestampValidator timestampValidator = new JwtTimestampValidator(skew);
        timestampValidator.setClock(clock);
        timestampValidator.setAllowEmptyExpiryClaim(false);
        timestampValidator.setAllowEmptyNotBeforeClaim(true);

        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                List.of(
                        timestampValidator,
                        new JwtIssuerValidator(properties.getIssuer()),
                        new JwtAudienceValidator(properties.getAudience()),
                        new SubjectUuidValidator(),
                        new RolesValidator())));
        return decoder;
    }

    private static final class RequiredKeyIdJwsKeySelector implements JWSKeySelector<SecurityContext> {

        private final JWSVerificationKeySelector<SecurityContext> delegate;

        private RequiredKeyIdJwsKeySelector(JWSVerificationKeySelector<SecurityContext> delegate) {
            this.delegate = delegate;
        }

        @Override
        public List<? extends Key> selectJWSKeys(JWSHeader header, SecurityContext context)
                throws KeySourceException {
            String kid = header.getKeyID();
            if (kid == null || kid.isBlank()) {
                return List.of();
            }
            return delegate.selectJWSKeys(header, context);
        }
    }

    private static final class SubjectUuidValidator implements OAuth2TokenValidator<Jwt> {

        @Override
        public OAuth2TokenValidatorResult validate(Jwt jwt) {
            String subject = jwt.getSubject();
            if (subject == null || subject.isBlank()) {
                return OAuth2TokenValidatorResult.failure(INVALID_TOKEN_ERROR);
            }
            UUID subjectId;
            try {
                subjectId = UUID.fromString(subject);
            } catch (IllegalArgumentException exception) {
                return OAuth2TokenValidatorResult.failure(INVALID_TOKEN_ERROR);
            }
            if (!subjectId.toString().equalsIgnoreCase(subject)) {
                return OAuth2TokenValidatorResult.failure(INVALID_TOKEN_ERROR);
            }
            return OAuth2TokenValidatorResult.success();
        }
    }

    private static final class RolesValidator implements OAuth2TokenValidator<Jwt> {

        @Override
        public OAuth2TokenValidatorResult validate(Jwt jwt) {
            Object rolesClaim = jwt.getClaim("roles");
            if (!(rolesClaim instanceof List<?> roleList) || roleList.isEmpty()) {
                return OAuth2TokenValidatorResult.failure(INVALID_TOKEN_ERROR);
            }
            Set<Role> roles = java.util.EnumSet.noneOf(Role.class);
            for (Object value : roleList) {
                if (!(value instanceof String roleName)) {
                    return OAuth2TokenValidatorResult.failure(INVALID_TOKEN_ERROR);
                }
                Role role;
                try {
                    role = Role.valueOf(roleName);
                } catch (IllegalArgumentException exception) {
                    return OAuth2TokenValidatorResult.failure(INVALID_TOKEN_ERROR);
                }
                if (!roles.add(role)) {
                    return OAuth2TokenValidatorResult.failure(INVALID_TOKEN_ERROR);
                }
            }
            return OAuth2TokenValidatorResult.success();
        }
    }
}
