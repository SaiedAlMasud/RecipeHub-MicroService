package com.recipehub.auth.token;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "auth.refresh")
public class AuthRefreshProperties {

    private Duration tokenTtl = Duration.ofDays(7);
    private Duration familyTtl = Duration.ofDays(30);
    private boolean cookieSecure = true;

    public Duration getTokenTtl() {
        return tokenTtl;
    }

    public void setTokenTtl(Duration tokenTtl) {
        this.tokenTtl = tokenTtl;
    }

    public Duration getFamilyTtl() {
        return familyTtl;
    }

    public void setFamilyTtl(Duration familyTtl) {
        this.familyTtl = familyTtl;
    }

    public boolean isCookieSecure() {
        return cookieSecure;
    }

    public void setCookieSecure(boolean cookieSecure) {
        this.cookieSecure = cookieSecure;
    }
}
