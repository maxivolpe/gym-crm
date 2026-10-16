package com.gymcrm.domain;

import com.gymcrm.exception.ConflictException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserActiveStatusTest {

    private User user(boolean active) {
        return new User("Ana", "Lopez", "Ana.Lopez", "pw", active);
    }

    @Test
    void changeActiveStatus_cambiaDeEstado() {
        User user = user(true);

        user.changeActiveStatus(false);
        assertFalse(user.isActive());

        user.changeActiveStatus(true);
        assertTrue(user.isActive());
    }

    @Test
    void changeActiveStatus_alMismoEstado_lanzaConflictException_noIdempotente() {
        User activo = user(true);
        User inactivo = user(false);

        assertThrows(ConflictException.class, () -> activo.changeActiveStatus(true));
        assertThrows(ConflictException.class, () -> inactivo.changeActiveStatus(false));
    }

    @Test
    void changeActiveStatus_alFallar_noAlteraElEstado() {
        User user = user(true);

        assertThrows(ConflictException.class, () -> user.changeActiveStatus(true));

        assertTrue(user.isActive());
    }
}
