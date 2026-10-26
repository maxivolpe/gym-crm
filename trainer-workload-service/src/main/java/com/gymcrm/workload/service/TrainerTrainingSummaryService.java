package com.gymcrm.workload.service;

import com.gymcrm.workload.dto.MonthlyWorkloadResponse;
import com.gymcrm.workload.dto.TrainerWorkloadResponse;
import com.gymcrm.workload.dto.WorkloadUpdateRequest;
import com.gymcrm.workload.exception.ConcurrentWorkloadUpdateException;
import com.gymcrm.workload.exception.TrainerWorkloadNotFoundException;

import java.util.List;

/**
 * Casos de uso del microservicio sobre MongoDB (Task_NoSQL): procesar cada aviso que llega de gym-crm y consultar los
 * resumenes de entrenamientos de los trainers.
 */
public interface TrainerTrainingSummaryService {

    /**
     * Procesa un aviso (punto 3 del enunciado): busca el documento del trainer por username; si no existe lo crea con
     * el anio y el mes del entrenamiento; si existe, busca el anio y el mes que corresponden a la fecha (y los crea si
     * faltan) y le SUMA la duracion (ADD) o se la RESTA (DELETE); guarda el documento.
     *
     * <p>Es IDEMPOTENTE por mensaje: si el {@code messageId} ya se aplico a este trainer (el broker entrega al menos una
     * vez), no se vuelve a sumar ni restar nada. Es seguro llamarlo desde varios hilos o instancias a la vez, tambien
     * para un trainer que todavia no existe: ante un choque de escrituras relee el documento y vuelve a aplicar el
     * cambio.</p>
     *
     * @param messageId identificador unico del mensaje del broker ({@code JMSMessageID}); se conserva en las reentregas
     * @throws ConcurrentWorkloadUpdateException si tras varios reintentos otras escrituras seguian ganando
     */
    WorkloadUpdateResult updateWorkload(WorkloadUpdateRequest request, String messageId);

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

    /**
     * Resumenes de los trainers con ese nombre y apellido exactos (la busqueda que acelera el indice compuesto), por
     * username. Lista vacia si no hay ninguno.
     */
    List<TrainerWorkloadResponse> findByName(String firstName, String lastName);
}
