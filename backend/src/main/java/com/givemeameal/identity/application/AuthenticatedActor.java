package com.givemeameal.identity.application;

public record AuthenticatedActor(String issuer, String subject) {
    public AuthenticatedActor {
        if (issuer == null || issuer.isBlank() || subject == null || subject.isBlank()) {
            throw new IllegalArgumentException("Issuer and subject are required");
        }
    }
}
