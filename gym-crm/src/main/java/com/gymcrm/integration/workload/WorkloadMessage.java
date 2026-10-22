package com.gymcrm.integration.workload;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDate;

/**
 * El cuerpo JSON del mensaje que consume trainer-workload-service: es SU contrato, copiado aca a proposito. Los dos
 * servicios no comparten clases (se acoplarian), solo el contrato del mensaje; si el microservicio lo cambia, esta es
 * la unica clase de gym-crm que hay que tocar. La fecha lleva su formato explicito para no depender de como este
 * configurado el ObjectMapper.
 *
 * <p>En el cable el mensaje no dice "soy un {@code com.gymcrm...WorkloadMessage}" (eso ataria al consumidor a nuestros
 * nombres de clase): lleva el identificador logico {@link #TYPE_ID}, que cada servicio asocia a su propia clase.</p>
 */
record WorkloadMessage(
        String trainerUsername,
        String trainerFirstName,
        String trainerLastName,
        @JsonProperty("isActive") boolean isActive,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd") LocalDate trainingDate,
        int trainingDuration,
        String actionType) {

    /** Identificador logico del tipo de mensaje, igual en productor y consumidor. */
    static final String TYPE_ID = "workloadUpdate";

    static WorkloadMessage from(WorkloadNotice notice) {
        return new WorkloadMessage(notice.trainerUsername(), notice.trainerFirstName(), notice.trainerLastName(),
                notice.trainerActive(), notice.trainingDate(), notice.durationMinutes(), notice.action().name());
    }
}
