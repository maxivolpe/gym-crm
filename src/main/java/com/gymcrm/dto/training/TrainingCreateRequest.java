package com.gymcrm.dto.training;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.LocalDate;

/** Body de "Add Training" (endpoint 14). Sin trainingType: se deriva de la especialidad del trainer. */
public record TrainingCreateRequest(@NotBlank String traineeUsername, @NotBlank String trainerUsername,
                                     @NotBlank String trainingName, @NotNull LocalDate trainingDate,
                                     @Positive int trainingDuration) {
}
