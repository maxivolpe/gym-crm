package com.gymcrm.web.logging;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SensitiveDataRedactorTest {

    @Test
    void redactJson_enmascaraElCampoPassword() {
        String result = SensitiveDataRedactor.redactJson("{\"username\":\"Ana.Lopez\",\"password\":\"secreto123\"}");

        assertTrue(result.contains("\"password\":\"***\""));
        assertFalse(result.contains("secreto123"));
        assertTrue(result.contains("Ana.Lopez"));
    }

    @Test
    void redactJson_enmascaraNewPasswordYOldPassword_sinImportarMayusculas() {
        String result = SensitiveDataRedactor.redactJson(
                "{\"username\":\"Ana.Lopez\",\"OldPassword\":\"vieja\",\"NEWPASSWORD\":\"nueva\"}");

        assertFalse(result.contains("vieja"));
        assertFalse(result.contains("nueva"));
    }

    @Test
    void redactJson_camposAnidados_tambienSeEnmascaran() {
        String result = SensitiveDataRedactor.redactJson(
                "{\"user\":{\"username\":\"Ana.Lopez\",\"password\":\"secreto\"}}");

        assertFalse(result.contains("secreto"));
    }

    @Test
    void redactJson_sinCamposSensibles_quedaIgual() {
        String json = "{\"firstName\":\"Ana\",\"lastName\":\"Lopez\"}";

        assertEquals(json, removeWhitespace(SensitiveDataRedactor.redactJson(json)));
    }

    @Test
    void redactJson_textoNoJson_seDevuelveSinCambios() {
        assertEquals("no es json", SensitiveDataRedactor.redactJson("no es json"));
    }

    @Test
    void redactJson_vacioOBlanco_seDevuelveSinCambios() {
        assertEquals("", SensitiveDataRedactor.redactJson(""));
        assertEquals(null, SensitiveDataRedactor.redactJson(null));
    }

    private String removeWhitespace(String s) {
        return s.replaceAll("\\s", "");
    }
}
