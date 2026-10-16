package com.gymcrm.dto.auth;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoginRequestTest {

    @Test
    void toString_nuncaIncluyeElPassword() {
        String text = new LoginRequest("Ana.Lopez", "secreto123").toString();

        assertFalse(text.contains("secreto123"));
        assertTrue(text.contains("Ana.Lopez"));
    }
}
