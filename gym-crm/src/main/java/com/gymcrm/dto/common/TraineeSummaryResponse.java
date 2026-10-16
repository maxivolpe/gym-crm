package com.gymcrm.dto.common;

/** Referencia resumida a un trainee, anidada en las respuestas de perfil de Trainer. */
public record TraineeSummaryResponse(String traineeUsername, String traineeFirstName, String traineeLastName) {
}
