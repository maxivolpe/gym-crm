package com.gymcrm.dto.auth;

import com.gymcrm.security.jwt.IssuedToken;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Respuesta del login: el JWT y como usarlo. {@code tokenType} es siempre {@code Bearer} (el cliente
 * lo manda como {@code Authorization: Bearer <token>}) y {@code expiresIn} son los segundos que le
 * quedan de vida al token.
 */
public record LoginResponse(
        @Schema(description = "JWT firmado") String token,
        @Schema(example = "Bearer") String tokenType,
        @Schema(description = "Segundos hasta que el token expira") long expiresIn) {

    private static final String BEARER = "Bearer";

    public static LoginResponse from(IssuedToken issued) {
        return new LoginResponse(issued.value(), BEARER, issued.expiresInSeconds());
    }

    /** El toString() de un record imprimiria el token: se enmascara. */
    @Override
    public String toString() {
        return "LoginResponse[token=****, tokenType=" + tokenType + ", expiresIn=" + expiresIn + "]";
    }
}
