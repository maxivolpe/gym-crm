package com.gymcrm.web.security;

import com.gymcrm.exception.AccessDeniedException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SelfAccessGuardTest {

    @Test
    void requireSelf_mismoUsername_noLanza() {
        assertDoesNotThrow(() ->
                SelfAccessGuard.requireSelf(new Credentials("Ana.Lopez", "pw"), "Ana.Lopez"));
    }

    @Test
    void requireSelf_usernameDistinto_lanzaAccessDeniedException() {
        assertThrows(AccessDeniedException.class, () ->
                SelfAccessGuard.requireSelf(new Credentials("Ana.Lopez", "pw"), "Carlos.Diaz"));
    }
}
