package com.recipehub.testsupport.interaction;

import org.springframework.security.access.prepost.PreAuthorize;

public class SecurityTestService {

    @PreAuthorize("hasRole('ADMIN')")
    public String adminOnly() {
        return "admin";
    }
}
