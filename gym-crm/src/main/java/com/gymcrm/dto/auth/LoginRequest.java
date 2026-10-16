package com.gymcrm.dto.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/**
 * Body de "Login" (endpoint 3). Username y password van en el body de un POST, nunca en la URL de
 * un GET: los query params terminan en access logs, proxies y el historial del navegador, algo que
 * HTTPS no evita (protege el viaje de la request, no lo que tu propia infraestructura registra).
 */
public record LoginRequest(
        @NotBlank String username,
        @NotBlank @Schema(format = "password") String password) {

    /** El toString() de un record incluiria el password: se enmascara, como en {@code ChangePasswordRequest}. */
    @Override
    public String toString() {
        return "LoginRequest[username=" + username + ", password=****]";
    }
}
