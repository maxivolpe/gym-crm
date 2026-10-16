package com.gymcrm.dto.common;

/** Referencia resumida a un trainer, anidada en respuestas de Trainee y en la lista de no-asignados. */
public record TrainerSummaryResponse(String trainerUsername, String trainerFirstName,
                                      String trainerLastName, String trainerSpecialization) {
}
