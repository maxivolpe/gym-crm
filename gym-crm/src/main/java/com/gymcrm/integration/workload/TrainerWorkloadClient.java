package com.gymcrm.integration.workload;

/**
 * Puerto hacia trainer-workload-service: lo unico que el resto de gym-crm sabe de el. Hay dos implementaciones,
 * elegidas por {@code gymcrm.integration.workload.enabled}: la que publica en ActiveMQ y una que no hace nada. Asi el
 * resto del codigo no cambia ni se entera de si la mensajeria existe.
 */
public interface TrainerWorkloadClient {

    /**
     * Publica un aviso y espera la confirmacion del BROKER de que lo guardo (no la de trainer-workload-service, que
     * lo procesa despues, por su cuenta).
     *
     * @throws WorkloadServiceException si no se pudo confirmar; el tipo dice que se sabe del resultado
     */
    void send(WorkloadNotice notice);
}
