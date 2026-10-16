package com.gymcrm.security;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AuthenticatedUserTest {

    @Test
    void getName_esElUsername_asiAuthenticationGetNameFunciona() {
        AuthenticatedUser user = new AuthenticatedUser("Ana.Lopez", "jti-1", Instant.parse("2026-01-15T10:30:00Z"));

        assertEquals("Ana.Lopez", user.getName());
    }
}
