package com.gymcrm.security;

import com.gymcrm.exception.AccessDeniedException;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SelfAccessGuardTest {

    private static AuthenticatedUser caller(String username) {
        return new AuthenticatedUser(username, "jti-1", Instant.parse("2026-01-15T10:30:00Z"));
    }

    @Test
    void requireSelf_mismoUsername_noLanza() {
        assertDoesNotThrow(() -> SelfAccessGuard.requireSelf(caller("Ana.Lopez"), "Ana.Lopez"));
    }

    @Test
    void requireSelf_usernameDistinto_lanzaAccessDeniedException() {
        assertThrows(AccessDeniedException.class,
                () -> SelfAccessGuard.requireSelf(caller("Ana.Lopez"), "Carlos.Diaz"));
    }

    @Test
    void requireSelf_noIgnoraMayusculas_losUsernamesSonCaseSensitive() {
        assertThrows(AccessDeniedException.class,
                () -> SelfAccessGuard.requireSelf(caller("Ana.Lopez"), "ana.lopez"));
    }
}
