package com.gymcrm.dto.trainer;

import com.gymcrm.dto.FieldLimits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body de "Update Trainer Profile" (endpoint 9). {@code specialization} llega en el request pero
 * es de solo lectura (la especialidad no se puede cambiar por este endpoint, ver PDF nota "read
 * only"): el controller la ignora y reenvia la especialidad ACTUAL del trainer al service.
 */
public record TrainerUpdateRequest(
        @NotBlank @Size(max = FieldLimits.NAME_MAX) String firstName,
        @NotBlank @Size(max = FieldLimits.NAME_MAX) String lastName,
        String specialization,
        @NotNull Boolean isActive) {
}
