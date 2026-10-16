package com.gymcrm.dto.trainee;

import com.gymcrm.dto.FieldLimits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record TraineeUpdateRequest(
        @NotBlank @Size(max = FieldLimits.NAME_MAX) String firstName,
        @NotBlank @Size(max = FieldLimits.NAME_MAX) String lastName,
        LocalDate dateOfBirth,
        @Size(max = FieldLimits.TEXT_MAX) String address,
        @NotNull Boolean isActive) {
}
