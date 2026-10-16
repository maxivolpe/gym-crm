package com.gymcrm.dto.training;

import java.time.LocalDate;

/** Un item de "Get Trainer Trainings List" (endpoint 13): incluye el nombre del trainee. */
public record TrainerTrainingResponse(String trainingName, LocalDate trainingDate, String trainingType,
                                       int trainingDuration, String traineeName) {
}
