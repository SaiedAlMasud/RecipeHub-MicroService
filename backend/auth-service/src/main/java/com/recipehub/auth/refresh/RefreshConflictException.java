package com.recipehub.auth.refresh;

public class RefreshConflictException extends RuntimeException {

    public RefreshConflictException() {
        super("Refresh conflict");
    }
}
