package com.gymcrm.util;

import com.gymcrm.exception.ValidationException;

/**
 * Guardas de validacion de campos obligatorios (Nota 3), centralizadas para que los servicios las
 * invoquen antes de tocar el DAO. Metodos estaticos: no tienen estado ni dependencias, no vale la
 * pena hacerlas un bean. Cada una lanza {@link ValidationException} con un mensaje que nombra el
 * campo que falla.
 */
public final class Validations {

    private Validations() {
    }

    /** El texto no puede ser null ni estar en blanco. */
    public static void requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new ValidationException("El campo '" + fieldName + "' es obligatorio");
        }
    }

    /** El valor no puede ser null. */
    public static void requireNotNull(Object value, String fieldName) {
        if (value == null) {
            throw new ValidationException("El campo '" + fieldName + "' es obligatorio");
        }
    }

    /** El numero tiene que ser estrictamente mayor que cero (p. ej. la duracion de un training). */
    public static void requirePositive(long value, String fieldName) {
        if (value <= 0) {
            throw new ValidationException("El campo '" + fieldName + "' debe ser mayor que cero");
        }
    }
}
