package com.gymcrm.dto.trainer;

import com.gymcrm.dto.FieldLimits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TrainerRegistrationRequest(
        @NotBlank @Size(max = FieldLimits.NAME_MAX) String firstName,
        @NotBlank @Size(max = FieldLimits.NAME_MAX) String lastName,
        @NotBlank String specialization) {
}
