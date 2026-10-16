package com.gymcrm.dto.auth;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChangePasswordRequestTest {

    @Test
    void toString_nuncaIncluyeLosPasswords() {
        String text = new ChangePasswordRequest("Ana.Lopez", "vieja123", "nueva456").toString();

        assertFalse(text.contains("vieja123"));
        assertFalse(text.contains("nueva456"));
        assertTrue(text.contains("Ana.Lopez"));
    }
}
