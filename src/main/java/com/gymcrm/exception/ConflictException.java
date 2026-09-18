package com.gymcrm.exception;

/**
 * Se lanza cuando una operacion no idempotente se repite en un estado en el que ya no tiene efecto
 * (Nota 9: activar/desactivar Trainee o Trainer NO es idempotente, asi que pedir el estado en el
 * que ya esta es un error, no un no-op). Distinta de {@link ValidationException}: el request esta
 * bien formado, el conflicto es con el estado actual del recurso (semantica HTTP 409, no 400).
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
