package com.gymcrm.integration.workload;

/**
 * El aviso NO se entrego: no hay ninguna instancia registrada en Eureka, la conexion fue rechazada, el
 * servicio contesto 503 o el circuit breaker esta abierto (y ni siquiera se intento). Como nunca llego al
 * microservicio, no hay nada que compensar. Se traduce a 503.
 */
public class WorkloadUnavailableException extends WorkloadServiceException {

    public WorkloadUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
