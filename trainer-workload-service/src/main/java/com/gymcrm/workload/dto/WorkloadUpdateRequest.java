package com.gymcrm.workload.dto;

import com.gymcrm.workload.domain.ActionType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Aviso que gym-crm publica en la cola cada vez que se agenda (ADD) o se cancela (DELETE) un training de un
 * trainer: es el contenido (JSON) del mensaje que consume {@code WorkloadMessageListener}.
 *
 * <p>Mismas convenciones que gym-crm: {@code Boolean} con {@code @NotNull} para detectar un {@code isActive}
 * ausente, y {@code int} con {@code @Positive} (un campo ausente llega como 0 y se rechaza igual).</p>
 */
@Schema(description = "Aviso de que un training de un trainer se agendo (ADD) o se cancelo (DELETE)")
public record WorkloadUpdateRequest(
        @Schema(description = "Username del trainer", example = "John.Doe")
        @NotBlank @Size(max = 255) String trainerUsername,
        @Schema(description = "Nombre del trainer", example = "John")
        @NotBlank @Size(max = 255) String trainerFirstName,
        @Schema(description = "Apellido del trainer", example = "Doe")
        @NotBlank @Size(max = 255) String trainerLastName,
        @Schema(description = "Si el trainer esta activo", example = "true")
        @NotNull Boolean isActive,
        @Schema(description = "Fecha del training (yyyy-MM-dd)", example = "2026-10-16")
        @NotNull LocalDate trainingDate,
        @Schema(description = "Duracion del training, en minutos (de 1 a 1440: un training no dura mas de un dia)", example = "60")
        @Positive @Max(WorkloadUpdateRequest.MAX_DURATION_MINUTES) int trainingDuration,
        @Schema(description = "ADD suma la duracion al mes del training; DELETE la resta")
        @NotNull ActionType actionType) {

    /**
     * Un training no dura mas de un dia. El tope evita aceptar duraciones absurdas (y que la suma de un mes
     * desborde un int): es el mismo limite que valida gym-crm antes de agendar.
     */
    public static final int MAX_DURATION_MINUTES = 24 * 60;
}
