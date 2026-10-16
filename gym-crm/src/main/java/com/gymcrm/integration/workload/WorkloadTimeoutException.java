package com.gymcrm.integration.workload;

/**
 * El aviso se envio pero no volvio una respuesta valida a tiempo (timeout de lectura, o la conexion se
 * corto a mitad). <b>Es el caso ambiguo</b>: el microservicio puede haberlo aplicado o no, y el POST no es
 * idempotente. Por eso NUNCA se reintenta automaticamente (podria contarse dos veces) ni se compensa a
 * ciegas (se podria restar horas que nunca se sumaron). Queda registrado como ERROR para que se revise. Se
 * traduce a 504.
 */
public class WorkloadTimeoutException extends WorkloadServiceException {

    public WorkloadTimeoutException(String message, Throwable cause) {
        super(message, cause);
    }
}
