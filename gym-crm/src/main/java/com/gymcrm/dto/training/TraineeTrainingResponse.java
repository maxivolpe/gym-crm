package com.gymcrm.dto.training;

import java.time.LocalDate;

/** Un item de "Get Trainee Trainings List" (endpoint 12): incluye el nombre del trainer. */
public record TraineeTrainingResponse(String trainingName, LocalDate trainingDate, String trainingType,
                                       int trainingDuration, String trainerName) {
}
