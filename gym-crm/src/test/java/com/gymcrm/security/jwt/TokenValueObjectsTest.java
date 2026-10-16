package com.gymcrm.security.jwt;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Los objetos que cargan una credencial (token, secreto de firma) nunca la dejan salir por toString(), que es lo primero que termina en un log. */
class TokenValueObjectsTest {

    @Test
    void issuedToken_expiresInSeconds_esLaVigenciaDesdeLaEmision() {
        IssuedToken token = new IssuedToken("jwt", Instant.parse("2026-01-15T10:00:00Z"),
                Instant.parse("2026-01-15T10:30:00Z"));

        assertEquals(1800, token.expiresInSeconds());
    }

    @Test
    void issuedToken_toString_noIncluyeElToken() {
        IssuedToken token = new IssuedToken("eyJ-token-secreto", Instant.parse("2026-01-15T10:00:00Z"),
                Instant.parse("2026-01-15T10:30:00Z"));

        assertFalse(token.toString().contains("eyJ-token-secreto"));
        assertTrue(token.toString().contains("2026-01-15T10:30:00Z"));
    }

    @Test
    void jwtProperties_toString_noIncluyeElSecretoDeFirma() {
        JwtProperties properties = new JwtProperties("super-secreto-de-firma-123456789012", Duration.ofMinutes(30), "gym-crm");

        assertFalse(properties.toString().contains("super-secreto"));
        assertTrue(properties.toString().contains("gym-crm"));
    }

    @Test
    void invalidTokenException_guardaElMotivoYLaCausa() {
        Throwable cause = new IllegalStateException("causa");

        InvalidTokenException error = new InvalidTokenException(InvalidTokenException.Reason.EXPIRED, "Token expirado", cause);

        assertEquals(InvalidTokenException.Reason.EXPIRED, error.getReason());
        assertEquals(cause, error.getCause());
        assertEquals("Token expirado", error.getMessage());
    }
}
