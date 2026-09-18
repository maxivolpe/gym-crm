package com.gymcrm.dto.common;

import jakarta.validation.constraints.NotNull;

/** Body de los endpoints PATCH de activar/desactivar Trainee y Trainer (Nota 13: tipo Boolean). */
public record ActivationRequest(@NotNull Boolean isActive) {
}
