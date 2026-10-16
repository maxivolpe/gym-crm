package com.gymcrm.exception;

/**
 * Se lanza cuando se pide operar sobre una entidad (update,
 * un trainee/trainer) que no existe en el storage.
 * o crear un Training que referenciaRuntimeException a proposito: es un error de
 * uso del sistema (no una condicion recuperable esperada por el llamador
 * dentro del flujo normal),
 * asi que no queremos forzar un try/catch en cada punto de llamada
 * como pasaria con una checked exception.
 */
public class EntityNotFoundException extends RuntimeException {

    public EntityNotFoundException(String message) {
        super(message);
    }
}
