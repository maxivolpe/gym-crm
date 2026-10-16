package com.gymcrm.workload.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AudienceValidatorTest {

    private final AudienceValidator validator = new AudienceValidator("trainer-workload-service");

    @Test
    @DisplayName("acepta un token dirigido a este servicio")
    void aceptaElDestinatarioCorrecto() {
        assertThat(validator.validate(token("trainer-workload-service")).hasErrors()).isFalse();
    }

    @Test
    @DisplayName("acepta un token dirigido a varios destinatarios si uno de ellos es este servicio")
    void aceptaVariosDestinatariosSiEstaEste() {
        assertThat(validator.validate(token("otro-servicio", "trainer-workload-service")).hasErrors()).isFalse();
    }

    @Test
    @DisplayName("rechaza un token dirigido a otro servicio")
    void rechazaOtroDestinatario() {
        assertThat(validator.validate(token("otro-servicio")).hasErrors()).isTrue();
    }

    @Test
    @DisplayName("rechaza un token sin destinatario (como el de un usuario)")
    void rechazaUnTokenSinDestinatario() {
        Jwt withoutAudience = Jwt.withTokenValue("t").header("alg", "HS256").subject("gym-crm").build();

        assertThat(validator.validate(withoutAudience).hasErrors()).isTrue();
    }

    private static Jwt token(String... audience) {
        return Jwt.withTokenValue("t").header("alg", "HS256").subject("gym-crm")
                .claim("aud", List.of(audience)).build();
    }
}
