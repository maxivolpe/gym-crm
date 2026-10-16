package com.gymcrm.integration.workload;

/**
 * El microservicio respondio con un error HTTP que no es 503: un 4xx (token rechazado, aviso invalido: es un
 * bug o una mala configuracion de nuestro lado, no una caida) o un 5xx (fallo interno de ellos). Se traduce a 502.
 */
public class WorkloadRejectedException extends WorkloadServiceException {

    private final int remoteStatus;

    public WorkloadRejectedException(int remoteStatus, String message, Throwable cause) {
        super(message, cause);
        this.remoteStatus = remoteStatus;
    }

    /** Codigo HTTP con el que respondio el microservicio. */
    public int remoteStatus() {
        return remoteStatus;
    }
}
