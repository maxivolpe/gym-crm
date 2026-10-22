package com.gymcrm.workload.service;

import com.gymcrm.workload.dto.MonthlyWorkloadResponse;
import com.gymcrm.workload.dto.TrainerWorkloadResponse;
import com.gymcrm.workload.dto.WorkloadUpdateRequest;
import com.gymcrm.workload.exception.TrainerWorkloadNotFoundException;

/** Casos de uso del microservicio: registrar los avisos de gym-crm y consultar las horas de un trainer. */
public interface TrainerWorkloadService {

    /**
     * Registra el aviso de un mensaje: ADD suma la duracion al mes del training y DELETE la resta. Es IDEMPOTENTE por
     * mensaje: si ya se aplico un aviso con ese {@code messageId} (el broker lo entrego de nuevo), no se vuelve a
     * sumar ni restar nada. El id y el cambio de horas se confirman en una sola transaccion. Es seguro llamarlo desde
     * varios hilos a la vez, tambien para un trainer que todavia no existe.
     *
     * @param messageId identificador unico del mensaje del broker ({@code JMSMessageID}); se conserva en las reentregas
     */
    void updateWorkload(WorkloadUpdateRequest request, String messageId);

    /**
     * Resumen completo del trainer, por anio y mes.
     *
     * @throws TrainerWorkloadNotFoundException si nunca se recibio un aviso de ese trainer
     */
    TrainerWorkloadResponse getWorkload(String username);

    /**
     * Horas del trainer en un mes; 0 si ese mes no tuvo entrenamientos.
     *
     * @throws TrainerWorkloadNotFoundException si nunca se recibio un aviso de ese trainer
     */
    MonthlyWorkloadResponse getMonthlyWorkload(String username, int year, int month);
}
