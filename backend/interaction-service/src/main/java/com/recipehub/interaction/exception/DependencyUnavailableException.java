package com.recipehub.interaction.exception;

public class DependencyUnavailableException extends RuntimeException {

    public DependencyUnavailableException() {
        super("Dependency unavailable");
    }
}
