package com.recipehub.auth.throttle;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public class LoginThrottleHasher {

    private static final String ALGORITHM = "HmacSHA256";

    private final byte[] secret;

    public LoginThrottleHasher(String hmacSecret) {
        if (hmacSecret == null || hmacSecret.isBlank()) {
            throw new IllegalStateException(
                    "Login throttling HMAC secret must be configured");
        }
        this.secret = hmacSecret.getBytes(StandardCharsets.UTF_8);
    }

    public LoginThrottleKeys keysFor(String normalizedEmail, String clientIp) {
        return new LoginThrottleKeys(
                emailIpKey(normalizedEmail, clientIp),
                emailKey(normalizedEmail),
                ipKey(clientIp));
    }

    public String emailIpKey(String normalizedEmail, String clientIp) {
        return hmac("EMAIL_IP\0" + normalizedEmail + "\0" + clientIp);
    }

    public String emailKey(String normalizedEmail) {
        return hmac("EMAIL\0" + normalizedEmail);
    }

    public String ipKey(String clientIp) {
        return hmac("IP\0" + clientIp);
    }

    private String hmac(String value) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(secret, ALGORITHM));
            byte[] result = mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(result);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Unable to compute login throttle key", exception);
        }
    }
}
