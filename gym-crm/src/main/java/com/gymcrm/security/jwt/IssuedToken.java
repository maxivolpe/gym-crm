package com.gymcrm.security.jwt;

import java.time.Duration;
import java.time.Instant;

/**
 * Un JWT recien firmado junto con su vigencia.
 *
 * @param value     el token compacto ({@code header.payload.signature}); es una credencial
 * @param issuedAt  cuando se emitio
 * @param expiresAt cuando deja de ser valido
 */
public record IssuedToken(String value, Instant issuedAt, Instant expiresAt) {

    /** Vigencia en segundos desde la emision: es el {@code expiresIn} que se le informa al cliente. */
    public long expiresInSeconds() {
        return Duration.between(issuedAt, expiresAt).toSeconds();
    }

    /**
     * El toString() de un record imprimiria el token: un bearer token valido es tan sensible como
     * un password, y toString() es lo primero que termina en un log. Se enmascara, como en
     * {@link com.gymcrm.domain.User}.
     */
    @Override
    public String toString() {
        return "IssuedToken[value=****, issuedAt=" + issuedAt + ", expiresAt=" + expiresAt + "]";
    }
}
