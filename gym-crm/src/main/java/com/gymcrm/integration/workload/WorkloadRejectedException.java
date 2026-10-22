package com.gymcrm.integration.workload;

/**
 * El broker rechazo el aviso: credenciales de gym-crm invalidas, o el aviso ni siquiera se pudo convertir a JSON. Es
 * un error de configuracion o un bug de nuestro lado, no una caida del broker, y el aviso no se publico. Se traduce a 502.
 */
public class WorkloadRejectedException extends WorkloadServiceException {

    public WorkloadRejectedException(String message, Throwable cause) {
        super(message, cause);
    }
}
