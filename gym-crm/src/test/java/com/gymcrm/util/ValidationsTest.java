package com.gymcrm.util;

import com.gymcrm.exception.ValidationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ValidationsTest {

    @Test
    void requireText_conValor_noLanza() {
        assertDoesNotThrow(() -> Validations.requireText("Ana", "firstName"));
    }

    @Test
    void requireText_null_oBlanco_lanzaConElNombreDelCampo() {
        assertThrows(ValidationException.class, () -> Validations.requireText(null, "firstName"));
        ValidationException ex = assertThrows(ValidationException.class,
                () -> Validations.requireText("   ", "firstName"));
        assertTrue(ex.getMessage().contains("firstName"));
    }

    @Test
    void requireNotNull_null_lanza_noNull_noLanza() {
        assertThrows(ValidationException.class, () -> Validations.requireNotNull(null, "id"));
        assertDoesNotThrow(() -> Validations.requireNotNull(1L, "id"));
    }

    @Test
    void requirePositive_ceroYNegativo_lanzan_positivo_noLanza() {
        assertThrows(ValidationException.class, () -> Validations.requirePositive(0, "duration"));
        assertThrows(ValidationException.class, () -> Validations.requirePositive(-5, "duration"));
        assertDoesNotThrow(() -> Validations.requirePositive(1, "duration"));
    }
}
