package com.gymcrm.integration.workload;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDate;

/**
 * El cuerpo JSON que espera trainer-workload-service: es SU contrato, copiado aca a proposito. Los dos
 * servicios no comparten clases (se acoplarian), solo el contrato HTTP; si el microservicio lo cambia, esta
 * es la unica clase de gym-crm que hay que tocar. La fecha lleva su formato explicito para no depender de
 * como este configurado el ObjectMapper.
 */
record WorkloadRequest(
        String trainerUsername,
        String trainerFirstName,
        String trainerLastName,
        @JsonProperty("isActive") boolean isActive,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd") LocalDate trainingDate,
        int trainingDuration,
        String actionType) {

    static WorkloadRequest from(WorkloadNotice notice) {
        return new WorkloadRequest(notice.trainerUsername(), notice.trainerFirstName(), notice.trainerLastName(),
                notice.trainerActive(), notice.trainingDate(), notice.durationMinutes(), notice.action().name());
    }
}
