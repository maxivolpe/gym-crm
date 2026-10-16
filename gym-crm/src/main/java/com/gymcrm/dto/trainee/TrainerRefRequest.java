package com.gymcrm.dto.trainee;

import jakarta.validation.constraints.NotBlank;

/** Un elemento de la lista de trainers pedida en "Update Trainee's Trainer List" (endpoint 11). */
public record TrainerRefRequest(@NotBlank String trainerUsername) {
}
