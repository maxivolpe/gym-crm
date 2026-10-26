package com.gymcrm.workload.mapper;

import com.gymcrm.workload.domain.TrainerTrainingSummary;
import com.gymcrm.workload.dto.MonthlyWorkloadResponse;
import com.gymcrm.workload.dto.TrainerWorkloadResponse;
import com.gymcrm.workload.dto.TrainerWorkloadResponse.MonthWorkload;
import com.gymcrm.workload.dto.TrainerWorkloadResponse.YearWorkload;

import java.time.YearMonth;

/**
 * Convierte el documento de Mongo ({@link TrainerTrainingSummary}) en las respuestas de la API. El documento ya guarda
 * los anios y los meses ordenados y anidados como la respuesta, asi que es una copia campo a campo: la API no
 * expone nunca el documento mismo (ni sus campos tecnicos, como la version o los ids de mensajes).
 */
public final class TrainerTrainingSummaryMapper {

    private TrainerTrainingSummaryMapper() {
    }

    public static TrainerWorkloadResponse toResponse(TrainerTrainingSummary summary) {
        return new TrainerWorkloadResponse(summary.getUsername(), summary.getFirstName(), summary.getLastName(),
                summary.isActive(),
                summary.getYears().stream()
                        .map(year -> new YearWorkload(year.getYear(), year.getMonths().stream()
                                .map(month -> new MonthWorkload(month.getMonth(), month.getTrainingSummaryDuration()))
                                .toList()))
                        .toList());
    }

    public static MonthlyWorkloadResponse toMonthlyResponse(TrainerTrainingSummary summary, YearMonth period) {
        return new MonthlyWorkloadResponse(summary.getUsername(), period.getYear(), period.getMonthValue(),
                summary.minutesOf(period));
    }
}
