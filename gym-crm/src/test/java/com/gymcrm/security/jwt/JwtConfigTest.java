package com.gymcrm.security.jwt;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import javax.crypto.SecretKey;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtConfigTest {

    private static final String VALID_SECRET = "un-secreto-de-prueba-con-mas-de-32-caracteres";

    private final JwtConfig config = new JwtConfig();

    private static JwtProperties propertiesWith(String secret) {
        return new JwtProperties(secret, Duration.ofMinutes(30), "gym-crm");
    }

    private static MockEnvironment environment(String profile) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profile);
        return environment;
    }

    @Test
    void conSecretoValido_construyeLaClaveHmacSha256() {
        SecretKey key = config.jwtSigningKey(propertiesWith(VALID_SECRET), environment("prod"));

        assertEquals("HmacSHA256", key.getAlgorithm());
        assertArrayEquals(VALID_SECRET.getBytes(), key.getEncoded());
    }

    @Test
    void conSecretoDeExactamente32Bytes_esValido() {
        String exactly32 = "x".repeat(32);

        assertEquals(32, config.jwtSigningKey(propertiesWith(exactly32), environment("prod")).getEncoded().length);
    }

    @Test
    void conSecretoMasCortoQue32Bytes_fallaAlArrancarAunEnLocal() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> config.jwtSigningKey(propertiesWith("s3cr3t-x"), environment("local")));

        assertTrue(error.getMessage().contains("32"));
        assertFalse(error.getMessage().contains("s3cr3t-x"), "el mensaje no debe repetir el secreto configurado");
    }

    @Test
    void sinSecretoEnLocal_generaUnaClaveEfimeraDistintaEnCadaArranque() {
        SecretKey first = config.jwtSigningKey(propertiesWith(null), environment("local"));
        SecretKey second = config.jwtSigningKey(propertiesWith("  "), environment("local"));

        assertEquals("HmacSHA256", first.getAlgorithm());
        assertNotEquals(java.util.Arrays.toString(first.getEncoded()), java.util.Arrays.toString(second.getEncoded()));
    }

    @Test
    void sinSecretoNiPerfilActivo_seTrataComoLocal_porqueEsElPerfilPorDefecto() {
        MockEnvironment onlyDefaultProfile = new MockEnvironment();
        onlyDefaultProfile.setDefaultProfiles("local");

        assertEquals("HmacSHA256", config.jwtSigningKey(propertiesWith(null), onlyDefaultProfile).getAlgorithm());
    }

    @Test
    void sinSecretoFueraDeLocal_noArranca_nombrandoLaVariable() {
        for (String profile : new String[]{"dev", "stg", "prod"}) {
            IllegalStateException error = assertThrows(IllegalStateException.class,
                    () -> config.jwtSigningKey(propertiesWith(" "), environment(profile)));

            assertTrue(error.getMessage().contains("JWT_SECRET"), profile);
        }
    }
}
