package com.gymcrm.dto.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/**
 * Body de "Change Login" (endpoint 4): username, old password y new password, los tres
 * obligatorios, tal cual el enunciado.
 */
public record ChangePasswordRequest(
        @NotBlank String username,
        @NotBlank @Schema(format = "password") String oldPassword,
        @NotBlank @Schema(format = "password") String newPassword) {

    /** El toString() de un record incluiria ambos passwords: se enmascaran, como en {@code User} y {@code LoginRequest}. */
    @Override
    public String toString() {
        return "ChangePasswordRequest[username=" + username + ", oldPassword=****, newPassword=****]";
    }
}
