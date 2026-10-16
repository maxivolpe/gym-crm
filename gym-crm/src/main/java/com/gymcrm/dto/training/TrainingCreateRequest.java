package com.gymcrm.dto.training;

import com.gymcrm.dto.FieldLimits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** Body de "Add Training" (endpoint 14). Sin trainingType: se deriva de la especialidad del trainer. */
public record TrainingCreateRequest(
        @NotBlank String traineeUsername,
        @NotBlank String trainerUsername,
        @NotBlank @Size(max = FieldLimits.TEXT_MAX) String trainingName,
        @NotNull LocalDate trainingDate,
        @Positive @Max(TrainingCreateRequest.MAX_DURATION_MINUTES) int trainingDuration) {

    /** Un training no dura mas de un dia (en minutos). Es el mismo tope que valida trainer-workload-service. */
    public static final int MAX_DURATION_MINUTES = 24 * 60;
}
