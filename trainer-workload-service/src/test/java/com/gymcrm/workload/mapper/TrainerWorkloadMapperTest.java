package com.gymcrm.workload.mapper;

import com.gymcrm.workload.domain.TrainerWorkload;
import com.gymcrm.workload.dto.MonthlyWorkloadResponse;
import com.gymcrm.workload.dto.TrainerWorkloadResponse;
import com.gymcrm.workload.dto.TrainerWorkloadResponse.MonthWorkload;
import com.gymcrm.workload.dto.TrainerWorkloadResponse.YearWorkload;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;

class TrainerWorkloadMapperTest {

    @Test
    @DisplayName("agrupa los meses por anio y ordena anios y meses de menor a mayor")
    void toResponse_agrupaPorAnioYOrdena() {
        TrainerWorkload workload = new TrainerWorkload("John.Doe", "John", "Doe", true);
        // Se cargan a proposito desordenados.
        workload.addMinutes(YearMonth.of(2027, 1), 15);
        workload.addMinutes(YearMonth.of(2026, 11), 30);
        workload.addMinutes(YearMonth.of(2026, 3), 60);

        TrainerWorkloadResponse response = TrainerWorkloadMapper.toResponse(workload);

        assertThat(response.trainerUsername()).isEqualTo("John.Doe");
        assertThat(response.trainerFirstName()).isEqualTo("John");
        assertThat(response.trainerLastName()).isEqualTo("Doe");
        assertThat(response.trainerStatus()).isTrue();
        assertThat(response.years()).extracting(YearWorkload::year).containsExactly(2026, 2027);
        assertThat(response.years().get(0).months())
                .containsExactly(new MonthWorkload(3, 60), new MonthWorkload(11, 30));
        assertThat(response.years().get(1).months()).containsExactly(new MonthWorkload(1, 15));
    }

    @Test
    @DisplayName("un trainer sin horas devuelve la lista de anios vacia y conserva su estado")
    void toResponse_sinHoras_devuelveAniosVacios() {
        TrainerWorkload workload = new TrainerWorkload("Jane.Roe", "Jane", "Roe", false);

        TrainerWorkloadResponse response = TrainerWorkloadMapper.toResponse(workload);

        assertThat(response.years()).isEmpty();
        assertThat(response.trainerStatus()).isFalse();
    }

    @Test
    @DisplayName("la respuesta de un mes trae los minutos de ese mes")
    void toMonthlyResponse_conHoras() {
        TrainerWorkload workload = new TrainerWorkload("John.Doe", "John", "Doe", true);
        workload.addMinutes(YearMonth.of(2026, 10), 120);

        MonthlyWorkloadResponse response = TrainerWorkloadMapper.toMonthlyResponse(workload, YearMonth.of(2026, 10));

        assertThat(response).isEqualTo(new MonthlyWorkloadResponse("John.Doe", 2026, 10, 120));
    }

    @Test
    @DisplayName("un mes sin entrenamientos responde con 0 minutos, no con error")
    void toMonthlyResponse_mesSinHoras_devuelveCero() {
        TrainerWorkload workload = new TrainerWorkload("John.Doe", "John", "Doe", true);
        workload.addMinutes(YearMonth.of(2026, 10), 120);

        MonthlyWorkloadResponse response = TrainerWorkloadMapper.toMonthlyResponse(workload, YearMonth.of(2026, 11));

        assertThat(response.trainingSummaryDuration()).isZero();
        assertThat(response.month()).isEqualTo(11);
    }
}
