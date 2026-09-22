package com.gymcrm.dto.trainee;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * Body de "Update Trainee's Trainer List" (endpoint 11); el trainee objetivo llega por el path.
 * "Required" del PDF = el campo tiene que venir; una lista vacia es valida: PUT REEMPLAZA la
 * coleccion, y {@code []} es la forma de desasignar a todos los trainers.
 */
public record UpdateTraineeTrainersRequest(@NotNull @Valid List<TrainerRefRequest> trainersList) {
}
