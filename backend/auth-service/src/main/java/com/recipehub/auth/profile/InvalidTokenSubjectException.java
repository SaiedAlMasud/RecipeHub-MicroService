package com.recipehub.auth.profile;

public class InvalidTokenSubjectException extends RuntimeException {

    public InvalidTokenSubjectException() {
        super("Token subject does not identify an active user");
    }
}
