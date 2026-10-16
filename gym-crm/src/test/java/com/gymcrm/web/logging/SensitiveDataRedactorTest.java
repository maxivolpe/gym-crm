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
    void redactJson_enmascaraElTokenJwt_deLaRespuestaDelLoginYDelAlta() {
        String result = SensitiveDataRedactor.redactJson(
                "{\"username\":\"Ana.Lopez\",\"password\":\"secreto\",\"token\":\"eyJhbGciOiJIUzI1NiJ9.payload.firma\"}");

        assertTrue(result.contains("\"token\":\"***\""));
        assertFalse(result.contains("eyJ"));
        assertFalse(result.contains("secreto"));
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
    void redactJson_textoNoJson_seOmiteEnVezDeLoguearloTalCual() {
        assertEquals(SensitiveDataRedactor.UNPARSEABLE_BODY, SensitiveDataRedactor.redactJson("no es json"));
    }

    @Test
    void redactJson_jsonMalFormadoConUnPassword_faltaCerrado_noLoDevuelve() {
        String result = SensitiveDataRedactor.redactJson("{\"newPassword\": s3creto}");

        assertFalse(result.contains("s3creto"));
    }

    @Test
    void redactQueryString_enmascaraLosParametrosSensiblesYDejaElResto() {
        String result = SensitiveDataRedactor.redactQueryString(
                "periodFrom=2026-01-01&password=secreto&trainerName=Ana&NewPassword=otra");

        assertEquals("periodFrom=2026-01-01&password=***&trainerName=Ana&NewPassword=***", result);
    }

    @Test
    void redactQueryString_tambienEnmascaraUnTokenEnLaUrl() {
        assertEquals("a=1&token=***", SensitiveDataRedactor.redactQueryString("a=1&token=eyJabc.def.ghi"));
    }

    @Test
    void redactQueryString_tambienEnmascaraAccessToken_unTokenPasadoPorLaUrlNoPuedeQuedarEnElLog() {
        assertEquals("a=1&access_token=***&page=2",
                SensitiveDataRedactor.redactQueryString("a=1&access_token=eyJabc.def.ghi&page=2"));
        assertEquals("mytoken=1", SensitiveDataRedactor.redactQueryString("mytoken=1"));
    }

    @Test
    void redactJson_tambienEnmascaraAccessToken() {
        assertEquals("{\"access_token\":\"***\",\"ok\":1}",
                SensitiveDataRedactor.redactJson("{\"access_token\":\"eyJabc\",\"ok\":1}"));
    }

    @Test
    void redactQueryString_sinParametrosSensibles_quedaIgual_yNullYVacioSePreservan() {
        assertEquals("trainingType=YOGA", SensitiveDataRedactor.redactQueryString("trainingType=YOGA"));
        assertEquals(null, SensitiveDataRedactor.redactQueryString(null));
        assertEquals("", SensitiveDataRedactor.redactQueryString(""));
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
