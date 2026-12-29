package com.recipehub.interaction.jwt;

import java.nio.file.Path;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "interaction.jwt")
public class JwtProperties {

    private String issuer = "recipehub-auth";
    private String audience = "recipehub-api";
    private Duration clockSkew = Duration.ofSeconds(60);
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

    public Duration getClockSkew() {
        return clockSkew;
    }

    public void setClockSkew(Duration clockSkew) {
        this.clockSkew = clockSkew;
    }

    public Path getPublicJwksPath() {
        return publicJwksPath;
    }

    public void setPublicJwksPath(Path publicJwksPath) {
        this.publicJwksPath = publicJwksPath;
    }
}
