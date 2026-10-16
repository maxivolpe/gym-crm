package com.gymcrm.dto.trainer;

import com.gymcrm.dto.common.TraineeSummaryResponse;

import java.util.List;

/** Respuesta de "Get Trainer Profile" (endpoint 8). */
public record TrainerProfileResponse(String firstName, String lastName, String specialization,
                                      boolean isActive, List<TraineeSummaryResponse> traineesList) {
}
