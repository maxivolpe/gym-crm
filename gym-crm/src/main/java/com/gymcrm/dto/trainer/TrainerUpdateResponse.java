package com.gymcrm.dto.trainer;

import com.gymcrm.dto.common.TraineeSummaryResponse;

import java.util.List;

/** Respuesta de "Update Trainer Profile" (endpoint 9): a diferencia de la 8, incluye el username. */
public record TrainerUpdateResponse(String username, String firstName, String lastName,
                                     String specialization, boolean isActive,
                                     List<TraineeSummaryResponse> traineesList) {
}
