package com.recipehub.auth.jwt;

import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class JwksController {

    private final JwtKeyMaterial keyMaterial;

    public JwksController(JwtKeyMaterial keyMaterial) {
        this.keyMaterial = keyMaterial;
    }

    @GetMapping(path = "/.well-known/jwks.json", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> publicJwks() {
        return keyMaterial.publicKeys().toPublicJwksJson();
    }
}
