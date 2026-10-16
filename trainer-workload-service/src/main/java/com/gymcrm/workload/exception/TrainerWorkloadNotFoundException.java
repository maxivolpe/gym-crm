package com.gymcrm.workload.exception;

/**
 * Se consulto el workload de un trainer del que nunca se recibio ningun aviso. La capa REST la
 * traduce a 404.
 */
public class TrainerWorkloadNotFoundException extends RuntimeException {

    public TrainerWorkloadNotFoundException(String username) {
        super("No hay workload registrado para el trainer '" + username + "'");
    }
}
