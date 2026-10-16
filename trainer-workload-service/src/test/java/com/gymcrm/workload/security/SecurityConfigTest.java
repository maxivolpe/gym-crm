package com.gymcrm.workload.security;

import com.gymcrm.workload.support.TestTokens;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** El decodificador y las reglas del secreto, sin levantar Spring. */
class SecurityConfigTest {

    private static final String SECRET = "unit-test-secret-0123456789-abcdefghijklmnop";

    private final ServiceJwtProperties properties = new ServiceJwtProperties(SECRET, "gym-crm",
            "trainer-workload-service");

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    @DisplayName("sin secreto el servicio no arranca, y el mensaje nombra la variable de entorno")
    void secretoFaltante_noArranca(String missing) {
        assertThatThrownBy(() -> SecurityConfig.requireSecret(missing))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SERVICE_JWT_SECRET");
    }

    @Test
    @DisplayName("un secreto de menos de 32 bytes se rechaza sin imprimir su valor")
    void secretoCorto_seRechazaSinMostrarloEnElMensaje() {
        String shortSecret = "corto-pero-secreto";

        assertThatThrownBy(() -> SecurityConfig.requireSecret(shortSecret))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("demasiado corto")
                .hasMessageNotContaining(shortSecret);
    }

    @Test
    @DisplayName("un secreto de 32 bytes o mas se acepta")
    void secretoValido_seAcepta() {
        assertThat(SecurityConfig.requireSecret(SECRET)).hasSize(SECRET.length());
    }

    @Test
    @DisplayName("el decodificador acepta un token valido y expone sus claims")
    void decoder_aceptaUnTokenValido() {
        JwtDecoder decoder = new SecurityConfig().jwtDecoder(properties);

        Jwt jwt = decoder.decode(TestTokens.from(properties).writer());

        assertThat(jwt.getSubject()).isEqualTo("gym-crm");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("gym-crm");
        assertThat(jwt.getAudience()).containsExactly("trainer-workload-service");
        assertThat(jwt.<String>getClaim("scope")).isEqualTo(WorkloadScopes.WRITE);
    }

    @Test
    @DisplayName("el decodificador rechaza un token firmado con otra clave")
    void decoder_rechazaOtraClave() {
        JwtDecoder decoder = new SecurityConfig().jwtDecoder(properties);
        ServiceJwtProperties otherSecret = new ServiceJwtProperties("otro-secreto-distinto-0123456789-abcdefghij",
                "gym-crm", "trainer-workload-service");

        assertThatThrownBy(() -> decoder.decode(TestTokens.from(otherSecret).writer()))
                .isInstanceOf(BadJwtException.class);
    }

    @Test
    @DisplayName("el toString de la configuracion no imprime el secreto")
    void properties_toStringOcultaElSecreto() {
        assertThat(properties.toString()).doesNotContain(SECRET).contains("secret=****");
    }
}
