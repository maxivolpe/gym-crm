package com.gymcrm.security.jwt;

import java.time.Instant;

/**
 * Registro de los tokens que su dueno invalido con el logout. Un JWT es autocontenido y el servidor
 * no guarda estado de las sesiones, asi que, sin esto, un token seguiria valido hasta su
 * {@code exp} aunque el usuario "cerrara sesion". Se guarda solo el {@code jti} (nunca el token) y
 * unicamente hasta que el token venza por si solo: despues ya no hace falta recordarlo.
 */
public interface RevokedTokenStore {

    /** Marca el token como revocado hasta {@code expiresAt}. Idempotente. */
    void revoke(String tokenId, Instant expiresAt);

    boolean isRevoked(String tokenId);
}
