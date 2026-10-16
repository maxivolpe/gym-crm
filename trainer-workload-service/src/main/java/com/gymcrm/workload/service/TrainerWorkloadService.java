package com.gymcrm.workload.service;

import com.gymcrm.workload.dto.MonthlyWorkloadResponse;
import com.gymcrm.workload.dto.TrainerWorkloadResponse;
import com.gymcrm.workload.dto.WorkloadUpdateRequest;
import com.gymcrm.workload.exception.TrainerWorkloadNotFoundException;

/** Casos de uso del microservicio: registrar los avisos de gym-crm y consultar las horas de un trainer. */
public interface TrainerWorkloadService {

    /**
     * Registra un aviso: ADD suma la duracion al mes del training y DELETE la resta. Es seguro
     * llamarlo desde varios hilos a la vez, tambien para un trainer que todavia no existe.
     */
    void updateWorkload(WorkloadUpdateRequest request);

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
