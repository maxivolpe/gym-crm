package com.gymcrm.workload.mapper;

import com.gymcrm.workload.domain.MonthlyWorkload;
import com.gymcrm.workload.domain.TrainerWorkload;
import com.gymcrm.workload.dto.MonthlyWorkloadResponse;
import com.gymcrm.workload.dto.TrainerWorkloadResponse;
import com.gymcrm.workload.dto.TrainerWorkloadResponse.MonthWorkload;
import com.gymcrm.workload.dto.TrainerWorkloadResponse.YearWorkload;

import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Convierte el agregado {@link TrainerWorkload} (filas planas anio/mes) en las respuestas de la API
 * (anios con sus meses adentro). Se llama DENTRO de la transaccion del servicio: la lista de meses
 * es LAZY y fuera de ella no se podria leer.
 */
public final class TrainerWorkloadMapper {

    private TrainerWorkloadMapper() {
    }

    public static TrainerWorkloadResponse toResponse(TrainerWorkload workload) {
        // TreeMap ordena los anios; el sorted previo ordena los meses dentro de cada anio.
        Map<Integer, List<MonthWorkload>> monthsByYear = workload.getMonths().stream()
                .sorted(Comparator.comparingInt(MonthlyWorkload::getYear)
                        .thenComparingInt(MonthlyWorkload::getMonth))
                .collect(Collectors.groupingBy(MonthlyWorkload::getYear, TreeMap::new,
                        Collectors.mapping(month -> new MonthWorkload(month.getMonth(), month.getDurationMinutes()),
                                Collectors.toList())));

        List<YearWorkload> years = monthsByYear.entrySet().stream()
                .map(entry -> new YearWorkload(entry.getKey(), entry.getValue()))
                .toList();

        return new TrainerWorkloadResponse(workload.getUsername(), workload.getFirstName(),
                workload.getLastName(), workload.isActive(), years);
    }

    public static MonthlyWorkloadResponse toMonthlyResponse(TrainerWorkload workload, YearMonth period) {
        return new MonthlyWorkloadResponse(workload.getUsername(), period.getYear(), period.getMonthValue(),
                workload.minutesOf(period));
    }
}
