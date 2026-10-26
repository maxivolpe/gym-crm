package com.gymcrm.workload.mapper;

import com.gymcrm.workload.domain.TrainerTrainingSummary;
import com.gymcrm.workload.dto.MonthlyWorkloadResponse;
import com.gymcrm.workload.dto.TrainerWorkloadResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;

class TrainerTrainingSummaryMapperTest {

    private static TrainerTrainingSummary summary() {
        TrainerTrainingSummary summary = new TrainerTrainingSummary("John.Doe", "John", "Doe", true);
        summary.addMinutes(YearMonth.of(2027, 2), 15);
        summary.addMinutes(YearMonth.of(2026, 11), 45);
        summary.addMinutes(YearMonth.of(2026, 10), 90);
        summary.markProcessed("ID:secreto-tecnico");
        return summary;
    }

    @Test
    @DisplayName("la respuesta lleva los datos del trainer y sus anios y meses, de menor a mayor")
    void toResponse_copiaElDocumentoOrdenado() {
        TrainerWorkloadResponse response = TrainerTrainingSummaryMapper.toResponse(summary());

        assertThat(response.trainerUsername()).isEqualTo("John.Doe");
        assertThat(response.trainerFirstName()).isEqualTo("John");
        assertThat(response.trainerLastName()).isEqualTo("Doe");
        assertThat(response.trainerStatus()).isTrue();
        assertThat(response.years()).extracting(TrainerWorkloadResponse.YearWorkload::year).containsExactly(2026, 2027);
        assertThat(response.years().get(0).months()).extracting(TrainerWorkloadResponse.MonthWorkload::month)
                .containsExactly(10, 11);
        assertThat(response.years().get(0).months().get(0).trainingSummaryDuration()).isEqualTo(90);
        assertThat(response.years().get(1).months().get(0).trainingSummaryDuration()).isEqualTo(15);
    }

    @Test
    @DisplayName("la respuesta nunca expone los campos tecnicos del documento (version, ids de mensajes)")
    void toResponse_noExponeCamposTecnicos() {
        assertThat(TrainerTrainingSummaryMapper.toResponse(summary()).toString())
                .doesNotContain("secreto-tecnico").doesNotContain("version");
    }

    @Test
    @DisplayName("un trainer sin horas devuelve la lista de anios vacia")
    void toResponse_sinHoras_aniosVacios() {
        TrainerTrainingSummary empty = new TrainerTrainingSummary("John.Doe", "John", "Doe", false);

        TrainerWorkloadResponse response = TrainerTrainingSummaryMapper.toResponse(empty);

        assertThat(response.years()).isEmpty();
        assertThat(response.trainerStatus()).isFalse();
    }

    @Test
    @DisplayName("la respuesta mensual trae los minutos del mes, o cero si no tuvo")
    void toMonthlyResponse_minutosODeCero() {
        MonthlyWorkloadResponse october = TrainerTrainingSummaryMapper.toMonthlyResponse(summary(),
                YearMonth.of(2026, 10));
        MonthlyWorkloadResponse december = TrainerTrainingSummaryMapper.toMonthlyResponse(summary(),
                YearMonth.of(2026, 12));

        assertThat(october.trainerUsername()).isEqualTo("John.Doe");
        assertThat(october.year()).isEqualTo(2026);
        assertThat(october.month()).isEqualTo(10);
        assertThat(october.trainingSummaryDuration()).isEqualTo(90);
        assertThat(december.trainingSummaryDuration()).isZero();
    }
}
