package com.gymcrm.integration.workload;

/**
 * El aviso NO se publico: el broker de mensajeria no esta disponible (conexion rechazada, host desconocido) o no tiene
 * recursos. Como nunca llego a la cola, no hay nada que compensar. Se traduce a 503.
 */
public class WorkloadUnavailableException extends WorkloadServiceException {

    public WorkloadUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
