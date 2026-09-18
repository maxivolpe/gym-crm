package com.gymcrm.dto.trainer;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Body de "Update Trainer Profile" (endpoint 9). {@code specialization} llega en el request pero
 * es de solo lectura (la especialidad no se puede cambiar por este endpoint, ver PDF nota "read
 * only"): el controller la ignora y reenvia la especialidad ACTUAL del trainer al service.
 */
public record TrainerUpdateRequest(@NotBlank String firstName, @NotBlank String lastName,
                                    String specialization, @NotNull Boolean isActive) {
}
