package com.gymcrm.workload.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Horas de un trainer en un mes puntual (la consulta "cuantas horas tuvo X en tal mes"). */
@Schema(description = "Horas de un trainer en un mes")
public record MonthlyWorkloadResponse(
        @Schema(example = "John.Doe") String trainerUsername,
        @Schema(example = "2026") int year,
        @Schema(description = "Numero de mes (1 a 12)", example = "10") int month,
        @Schema(description = "Duracion total de los entrenamientos del mes, en minutos; 0 si no tuvo",
                example = "120")
        int trainingSummaryDuration) {
}
