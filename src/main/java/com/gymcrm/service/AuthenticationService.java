package com.gymcrm.service;

import com.gymcrm.domain.User;
import com.gymcrm.exception.AuthenticationException;

/**
 * Verifica y administra credenciales. Cubre los requerimientos 3 y 4 ("username and password
 * matching") y 7 y 8 ("password change"), y es el "gate" que la Nota 2 pide antes de cualquier
 * funcion que no sea el alta de un perfil.
 */
public interface AuthenticationService {

    /**
     * @return el {@link User} autenticado si el username existe y el password coincide.
     * @throws AuthenticationException si no hay match (mensaje generico, no distingue el motivo).
     */
    User authenticate(String username, String password);

    /**
     * Cambia el password del usuario (requerimientos 7 y 8). Verifica primero el password actual;
     * si no coincide lanza {@link AuthenticationException} y no toca nada.
     */
    void changePassword(String username, String oldPassword, String newPassword);
}
