package com.gymcrm.dto.trainee;

import com.gymcrm.dto.common.TrainerSummaryResponse;

import java.time.LocalDate;
import java.util.List;

/** Respuesta de "Update Trainee Profile" (endpoint 6): a diferencia de la 5, incluye el username. */
public record TraineeUpdateResponse(String username, String firstName, String lastName,
                                     LocalDate dateOfBirth, String address, boolean isActive,
                                     List<TrainerSummaryResponse> trainersList) {
}
