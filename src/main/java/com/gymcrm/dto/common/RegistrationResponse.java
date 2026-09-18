package com.gymcrm.dto.common;

import com.gymcrm.domain.User;

/** Respuesta comun al alta de Trainee o Trainer (endpoints 1 y 2): las credenciales generadas. */
public record RegistrationResponse(String username, String password) {

    public static RegistrationResponse from(User user) {
        return new RegistrationResponse(user.getUsername(), user.getPassword());
    }
}
