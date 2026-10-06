package com.gymcrm.security;

import java.security.Principal;
import java.time.Instant;

/**
 * Identidad del usuario autenticado en el request actual, reconstruida a partir de los claims de su
 * token JWT: es el {@code principal} del {@code Authentication} que deja
 * {@link com.gymcrm.security.jwt.JwtAuthenticationFilter} y lo que reciben los controllers con
 * {@code @AuthenticationPrincipal}.
 *
 * <p>Lleva el id y la expiracion del token (no solo el username) para que el logout sepa QUE token
 * revocar y por cuanto tiempo recordarlo. No contiene ninguna credencial: el password nunca viaja
 * en el token y, a partir del login, tampoco lo necesita nadie.</p>
 *
 * @param username  el {@code sub} del token
 * @param tokenId   el {@code jti} del token (identificador unico de esa emision)
 * @param expiresAt el {@code exp} del token
 */
public record AuthenticatedUser(String username, String tokenId, Instant expiresAt) implements Principal {

    @Override
    public String getName() {
        return username;
    }
}
