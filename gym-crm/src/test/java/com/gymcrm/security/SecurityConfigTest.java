package com.gymcrm.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Los beans de infraestructura de {@link SecurityConfig}; la cadena de filtros completa se prueba en SecurityIntegrationTest. */
class SecurityConfigTest {

    private final SecurityConfig config = new SecurityConfig();

    // ------------------------------------------------------------ salt + hash (Nota 2)

    @Test
    void passwordEncoder_hasheaConBcrypt_noGuardaElPasswordEnClaro() {
        PasswordEncoder encoder = config.passwordEncoder();

        String hash = encoder.encode("miPassword1");

        assertNotEquals("miPassword1", hash);
        assertTrue(hash.startsWith("$2a$10$"), "BCrypt, factor de costo 10");
        assertEquals(60, hash.length(), "cabe en la columna password (varchar 255)");
        assertTrue(encoder.matches("miPassword1", hash));
        assertFalse(encoder.matches("miPassword2", hash));
    }

    @Test
    void passwordEncoder_usaUnaSalAleatoriaPorHash_mismoPasswordDaHashesDistintos() {
        PasswordEncoder encoder = config.passwordEncoder();

        String first = encoder.encode("mismoPassword");
        String second = encoder.encode("mismoPassword");

        assertNotEquals(first, second, "dos usuarios con el mismo password no pueden tener el mismo hash");
        assertTrue(encoder.matches("mismoPassword", first));
        assertTrue(encoder.matches("mismoPassword", second));
    }

    // ------------------------------------------------------------ CORS (Nota 7)

    private static CorsProperties corsWith(List<String> origins) {
        return new CorsProperties(origins, List.of("GET", "POST"), List.of("Authorization", "Content-Type"),
                List.of("X-Transaction-Id"), Duration.ofHours(1));
    }

    private CorsConfiguration corsFor(CorsProperties properties) {
        UrlBasedCorsConfigurationSource source =
                (UrlBasedCorsConfigurationSource) config.corsConfigurationSource(properties);
        return source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/trainees"));
    }

    @Test
    void cors_aplicaLaPoliticaConfigurada() {
        CorsConfiguration cors = corsFor(corsWith(List.of("https://app.example.com")));

        assertEquals(List.of("https://app.example.com"), cors.getAllowedOrigins());
        assertEquals(List.of("GET", "POST"), cors.getAllowedMethods());
        assertEquals(List.of("Authorization", "Content-Type"), cors.getAllowedHeaders());
        assertEquals(List.of("X-Transaction-Id"), cors.getExposedHeaders());
        assertEquals(3600L, cors.getMaxAge());
    }

    @Test
    void cors_nuncaHabilitaCredenciales_elTokenViajaEnLaCabeceraNoEnCookies() {
        assertFalse(corsFor(corsWith(List.of("https://app.example.com"))).getAllowCredentials());
    }

    @Test
    void cors_sinOrigenesConfigurados_noPermiteNingunoPorDefecto() {
        CorsConfiguration cors = corsFor(corsWith(List.of()));

        assertTrue(cors.getAllowedOrigins().isEmpty());
        assertNull(cors.checkOrigin("https://evil.example"));
    }

    @Test
    void cors_seAplicaATodasLasRutas() {
        UrlBasedCorsConfigurationSource source =
                (UrlBasedCorsConfigurationSource) config.corsConfigurationSource(corsWith(List.of("https://a.example")));

        assertNotNull(source.getCorsConfiguration(new MockHttpServletRequest("POST", "/api/auth/login")));
        assertNotNull(source.getCorsConfiguration(new MockHttpServletRequest("GET", "/v3/api-docs")));
    }

    @Test
    void clock_esElRelojDelSistemaEnUtc() {
        assertEquals(Clock.systemUTC(), config.clock());
    }
}
