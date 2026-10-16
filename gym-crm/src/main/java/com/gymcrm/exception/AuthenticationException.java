package com.gymcrm.exception;

/**
 * Se lanza cuando el par usuario/contraseña que acompaña a una operacion no coincide con ningun
 * usuario registrado (Nota 2: toda funcion salvo el alta de perfiles se ejecuta solo despues de
 * autenticar). {@code RuntimeException} a proposito, mismo criterio que
 * {@link EntityNotFoundException}: es un error de uso, no una condicion recuperable del flujo
 * normal, y no queremos forzar un try/catch en cada llamada.
 *
 * <p>El mensaje es deliberadamente generico ("credenciales invalidas"): no distingue entre
 * "usuario inexistente" y "password incorrecto" para no revelar que usernames existen.</p>
 */
public class AuthenticationException extends RuntimeException {

    public AuthenticationException(String message) {
        super(message);
    }
}
