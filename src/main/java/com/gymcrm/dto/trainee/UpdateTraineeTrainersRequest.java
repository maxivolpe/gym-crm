package com.gymcrm.dto.trainee;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/** Body de "Update Trainee's Trainer List" (endpoint 11); el trainee objetivo llega por el path. */
public record UpdateTraineeTrainersRequest(@NotEmpty @Valid List<TrainerRefRequest> trainersList) {
}
