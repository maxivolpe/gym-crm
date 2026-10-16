package com.gymcrm.integration.workload;

/**
 * Raiz de las fallas al avisar a trainer-workload-service. Las tres subclases distinguen QUE SE SABE del
 * resultado, que es lo que decide si se puede compensar con seguridad:
 * <ul>
 *   <li>{@link WorkloadUnavailableException}: el aviso NO llego, seguro. Nada que deshacer.</li>
 *   <li>{@link WorkloadTimeoutException}: se envio pero no hubo respuesta a tiempo. NO se sabe si se aplico.</li>
 *   <li>{@link WorkloadRejectedException}: el servicio respondio con un error.</li>
 * </ul>
 * La capa REST traduce cada una a su codigo (503, 504 y 502) y la operacion de negocio se revierte entera.
 */
public abstract class WorkloadServiceException extends RuntimeException {

    protected WorkloadServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
