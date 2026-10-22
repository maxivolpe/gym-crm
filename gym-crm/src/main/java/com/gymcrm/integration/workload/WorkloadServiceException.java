package com.gymcrm.integration.workload;

/**
 * Raiz de las fallas al publicar un aviso para trainer-workload-service. Las tres subclases distinguen QUE SE SABE del
 * resultado, que es lo que decide si se puede compensar con seguridad:
 * <ul>
 *   <li>{@link WorkloadUnavailableException}: el aviso NO se publico, seguro. Nada que deshacer.</li>
 *   <li>{@link WorkloadTimeoutException}: se envio pero el broker no confirmo a tiempo. NO se sabe si quedo en la cola.</li>
 *   <li>{@link WorkloadRejectedException}: el broker lo rechazo (credenciales) o no se pudo armar el mensaje.</li>
 * </ul>
 * La capa REST traduce cada una a su codigo (503, 504 y 502) y la operacion de negocio se revierte entera.
 */
public abstract class WorkloadServiceException extends RuntimeException {

    protected WorkloadServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
