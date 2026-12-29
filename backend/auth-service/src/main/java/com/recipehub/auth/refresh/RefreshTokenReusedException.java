package com.recipehub.auth.refresh;

public class RefreshTokenReusedException extends RuntimeException {

    public RefreshTokenReusedException() {
        super("Invalid refresh token");
    }
}
