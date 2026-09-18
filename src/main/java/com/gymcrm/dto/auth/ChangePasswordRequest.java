package com.gymcrm.dto.auth;

import jakarta.validation.constraints.NotBlank;

/**
 * Body de "Change Login" (endpoint 4). Username y old password llegan por la cabecera
 * {@code Authorization: Basic} (ver {@code AuthController}), no repetidos aca.
 */
public record ChangePasswordRequest(@NotBlank String newPassword) {
}
