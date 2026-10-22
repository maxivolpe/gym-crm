package com.gymcrm.integration.workload;

/**
 * El aviso se envio pero el broker no confirmo a tiempo que lo guardo (o la conexion se corto a mitad). <b>Es el caso
 * ambiguo</b>: el aviso puede haber quedado en la cola o no, y reenviarlo podria contarlo dos veces. Por eso NUNCA se
 * reintenta automaticamente ni se compensa a ciegas (se podria restar horas que nunca se sumaron). Queda registrado
 * como ERROR para que se revise. Se traduce a 504.
 */
public class WorkloadTimeoutException extends WorkloadServiceException {

    public WorkloadTimeoutException(String message, Throwable cause) {
        super(message, cause);
    }
}
