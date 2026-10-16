package com.gymcrm.integration.workload;

/**
 * Puerto hacia trainer-workload-service: lo unico que el resto de gym-crm sabe de el. Hay dos
 * implementaciones, elegidas por {@code gymcrm.integration.workload.enabled}: la HTTP real y una que no hace
 * nada. Asi el resto del codigo no cambia ni se entera de si el microservicio existe.
 */
public interface TrainerWorkloadClient {

    /**
     * Entrega un aviso y espera la confirmacion (200).
     *
     * @throws WorkloadServiceException si no se pudo confirmar; el tipo dice que se sabe del resultado
     */
    void send(WorkloadNotice notice);
}
