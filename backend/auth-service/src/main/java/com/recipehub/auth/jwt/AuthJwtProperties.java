package com.recipehub.auth.jwt;

import java.nio.file.Path;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "auth.jwt")
public class AuthJwtProperties {

    private String issuer = "recipehub-auth";
    private String audience = "recipehub-api";
    private Duration accessTokenTtl = Duration.ofMinutes(15);
    private Duration clockSkew = Duration.ofSeconds(60);
    private Path privateKeyPath = Path.of("secrets/auth/private-key.pem");
    private Path publicJwksPath = Path.of("secrets/auth/public-jwks.json");

    public String getIssuer() {
        return issuer;
    }

    public void setIssuer(String issuer) {
        this.issuer = issuer;
    }

    public String getAudience() {
        return audience;
    }

    public void setAudience(String audience) {
        this.audience = audience;
    }

    public Duration getAccessTokenTtl() {
        return accessTokenTtl;
    }

    public void setAccessTokenTtl(Duration accessTokenTtl) {
        this.accessTokenTtl = accessTokenTtl;
    }

    public Duration getClockSkew() {
        return clockSkew;
    }

    public void setClockSkew(Duration clockSkew) {
        this.clockSkew = clockSkew;
    }

    public Path getPrivateKeyPath() {
        return privateKeyPath;
    }

    public void setPrivateKeyPath(Path privateKeyPath) {
        this.privateKeyPath = privateKeyPath;
    }

    public Path getPublicJwksPath() {
        return publicJwksPath;
    }

    public void setPublicJwksPath(Path publicJwksPath) {
        this.publicJwksPath = publicJwksPath;
    }
}
