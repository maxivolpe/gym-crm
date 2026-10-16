package com.gymcrm.exception;

/**
 * Se lanza cuando faltan campos obligatorios (o vienen vacios / fuera de rango) antes de un
 * create o un update (Nota 3: "pay attention on required field validation before Create/Update
 * action execution"). Es la primera linea de defensa, en la capa de servicio; el
 * {@code nullable = false} de las columnas es el respaldo a nivel de base.
 */
public class ValidationException extends RuntimeException {

    public ValidationException(String message) {
        super(message);
    }
}
