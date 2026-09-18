package com.gymcrm.dto.trainee;

import com.gymcrm.dto.common.TrainerSummaryResponse;

import java.time.LocalDate;
import java.util.List;

/** Respuesta de "Get Trainee Profile" (endpoint 5). */
public record TraineeProfileResponse(String firstName, String lastName, LocalDate dateOfBirth,
                                      String address, boolean isActive,
                                      List<TrainerSummaryResponse> trainersList) {
}
