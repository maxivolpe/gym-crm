package com.gymcrm.workload.web.logging;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SensitiveDataRedactorTest {

    @Test
    @DisplayName("enmascara los campos sensibles del JSON, sin importar mayusculas ni profundidad")
    void redactJson_enmascaraCamposSensibles() {
        String redacted = SensitiveDataRedactor.redactJson(
                "{\"trainerUsername\":\"John.Doe\",\"Token\":\"abc\",\"nested\":{\"password\":\"p\","
                        + "\"list\":[{\"access_token\":\"t\"},{\"ok\":1}]},\"authorization\":\"Bearer x\"}");

        assertThat(redacted).contains("\"trainerUsername\":\"John.Doe\"").contains("\"ok\":1")
                .doesNotContain("abc").doesNotContain("\"p\"").doesNotContain("Bearer x")
                .contains("\"Token\":\"***\"").contains("\"password\":\"***\"").contains("\"access_token\":\"***\"");
    }

    @Test
    @DisplayName("falla CERRADO: un cuerpo que no es JSON valido no se loguea")
    void redactJson_cuerpoInvalido_seOmite() {
        assertThat(SensitiveDataRedactor.redactJson("{\"token\": abc-sin-comillas"))
                .isEqualTo(SensitiveDataRedactor.UNPARSEABLE_BODY);
    }

    @Test
    @DisplayName("null y vacio pasan tal cual")
    void redactJson_nuloYVacio() {
        assertThat(SensitiveDataRedactor.redactJson(null)).isNull();
        assertThat(SensitiveDataRedactor.redactJson("  ")).isEqualTo("  ");
        assertThat(SensitiveDataRedactor.redactQueryString(null)).isNull();
        assertThat(SensitiveDataRedactor.redactQueryString("")).isEmpty();
    }

    @Test
    @DisplayName("enmascara access_token, token, password y secret en la URL y deja el resto")
    void redactQueryString_enmascara() {
        assertThat(SensitiveDataRedactor.redactQueryString("access_token=eyJabc.def&page=2&token=zzz&PASSWORD=p&secret=s"))
                .isEqualTo("access_token=***&page=2&token=***&PASSWORD=***&secret=***");
    }

    @Test
    @DisplayName("no toca parametros que solo CONTIENEN la palabra (mytoken, tokens)")
    void redactQueryString_noTocaParecidos() {
        assertThat(SensitiveDataRedactor.redactQueryString("mytoken=1&tokens=2&x=3"))
                .isEqualTo("mytoken=1&tokens=2&x=3");
    }
}
