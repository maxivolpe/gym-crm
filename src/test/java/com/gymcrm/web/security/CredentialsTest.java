package com.gymcrm.web.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CredentialsTest {

    @Test
    void toString_nuncaIncluyeElPassword() {
        String text = new Credentials("Ana.Lopez", "secreto123").toString();

        assertFalse(text.contains("secreto123"));
        assertTrue(text.contains("Ana.Lopez"));
    }

    @Test
    void accesores_yEqualsSiguenFuncionando() {
        Credentials credentials = new Credentials("Ana.Lopez", "pw");

        assertEquals("Ana.Lopez", credentials.username());
        assertEquals("pw", credentials.password());
        assertEquals(new Credentials("Ana.Lopez", "pw"), credentials);
    }
}
