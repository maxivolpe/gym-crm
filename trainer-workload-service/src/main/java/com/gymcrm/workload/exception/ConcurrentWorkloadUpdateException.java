package com.gymcrm.workload.exception;

/**
 * No se pudo guardar el workload de un trainer porque otras escrituras lo cambiaban a la vez, y se agotaron los
 * reintentos. Es transitoria: el aviso no se pierde, el consumidor lo devuelve a la cola y el broker lo reentrega.
 */
public class ConcurrentWorkloadUpdateException extends RuntimeException {

    public ConcurrentWorkloadUpdateException(String username, int attempts, Throwable cause) {
        super("No se pudo actualizar el workload del trainer '" + username + "' tras " + attempts
                + " intentos por escrituras concurrentes", cause);
    }
}
