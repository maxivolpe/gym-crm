package com.gymcrm.service;

import com.gymcrm.exception.AccountLockedException;
import com.gymcrm.exception.AuthenticationException;
import com.gymcrm.security.jwt.IssuedToken;

/**
 * Autenticacion y credenciales: login (que entrega el token JWT) y cambio de password. Es el UNICO
 * lugar donde se verifica un password: el resto de los servicios ya no reciben credenciales porque,
 * desde Spring Security, la cadena de filtros autentica cada request ANTES de llegar a ellos (Nota 2).
 */
public interface AuthenticationService {

    /**
     * Valida username + password y emite un JWT. Aplica el protector de fuerza bruta: 3 intentos
     * fallidos bloquean el username 5 minutos.
     *
     * @throws AuthenticationException si no hay match (mensaje generico: no distingue usuario
     *                                 inexistente de password incorrecto).
     * @throws AccountLockedException  si el username esta bloqueado; en ese caso ni se mira el password.
     */
    IssuedToken login(String username, String password);

    /** Emite un JWT para un usuario recien creado, que ya esta "logueado" tras el alta de su perfil. */
    IssuedToken issueToken(String username);

    /**
     * Cambia el password. Verifica primero el actual (con el mismo protector de fuerza bruta que el
     * login: si no, esto serviria para adivinar el password con un token robado); el nuevo se guarda
     * hasheado. Si no coincide el actual, lanza {@link AuthenticationException} y no toca nada.
     */
    void changePassword(String username, String oldPassword, String newPassword);
}
