package com.gymcrm.workload.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * Resumen de horas de un trainer, con la forma que pide el enunciado: datos del trainer y una lista
 * de anios, cada uno con su lista de meses y la duracion total de cada mes.
 */
@Schema(description = "Resumen de horas de un trainer, por anio y mes")
public record TrainerWorkloadResponse(
        @Schema(example = "John.Doe") String trainerUsername,
        @Schema(example = "John") String trainerFirstName,
        @Schema(example = "Doe") String trainerLastName,
        @Schema(description = "true si el trainer esta activo") boolean trainerStatus,
        @Schema(description = "Anios con entrenamientos, de menor a mayor") List<YearWorkload> years) {

    @Schema(description = "Horas de un anio")
    public record YearWorkload(
            @Schema(example = "2026") int year,
            @Schema(description = "Meses con entrenamientos, de menor a mayor") List<MonthWorkload> months) {
    }

    @Schema(description = "Horas de un mes")
    public record MonthWorkload(
            @Schema(description = "Numero de mes (1 a 12)", example = "10") int month,
            @Schema(description = "Duracion total de los entrenamientos del mes, en minutos", example = "120")
            int trainingSummaryDuration) {
    }
}
