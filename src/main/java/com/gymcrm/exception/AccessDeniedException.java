package com.gymcrm.exception;

/**
 * Se lanza cuando las credenciales autenticadas son validas pero pertenecen a una cuenta distinta
 * del username objetivo de la operacion (p. ej. Ana.Lopez autenticada intentando leer el perfil de
 * Carlos.Diaz). Es un caso distinto de {@link AuthenticationException}: aca la identidad SI se
 * verifico, lo que falta es autorizacion sobre ese recurso puntual (semantica HTTP 403, no 401).
 */
public class AccessDeniedException extends RuntimeException {

    public AccessDeniedException(String message) {
        super(message);
    }
}
