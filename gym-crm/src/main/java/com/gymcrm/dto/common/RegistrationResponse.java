package com.gymcrm.dto.common;

import com.gymcrm.domain.User;
import com.gymcrm.security.jwt.IssuedToken;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Respuesta comun al alta de Trainee o Trainer (endpoints 1 y 2): las credenciales generadas y un
 * token Bearer (JWT) para que el usuario recien creado ya pueda usar la API sin hacer login.
 *
 * <p>Es la unica vez que viaja el password en texto plano: en la base queda solo su hash BCrypt y no
 * hay endpoint que lo devuelva despues.</p>
 */
public record RegistrationResponse(
        String username,
        @Schema(format = "password") String password,
        @Schema(description = "JWT: enviarlo en las demas llamadas como 'Authorization: Bearer <token>'") String token) {

    public static RegistrationResponse of(User user, String rawPassword, IssuedToken token) {
        return new RegistrationResponse(user.getUsername(), rawPassword, token.value());
    }

    /** El toString() de un record imprimiria el password y el token: se enmascaran. */
    @Override
    public String toString() {
        return "RegistrationResponse[username=" + username + ", password=****, token=****]";
    }
}
