package com.gymcrm.integration.workload;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** El contrato JSON del mensaje: es lo unico que gym-crm y trainer-workload-service comparten. */
class WorkloadMessageTest {

    private static final WorkloadNotice NOTICE = new WorkloadNotice("Carlos.Diaz", "Carlos", "Diaz", true,
            LocalDate.of(2026, 10, 16), 45, WorkloadAction.DELETE);

    // El ObjectMapper de Boot (el que usa el convertidor): fechas como texto ISO y sin fallar ante campos extra.
    private final ObjectMapper mapper = Jackson2ObjectMapperBuilder.json().build();

    @Test
    @DisplayName("se arma con los datos del aviso, con la accion como texto")
    void from_copiaLosCampos() {
        WorkloadMessage message = WorkloadMessage.from(NOTICE);

        assertThat(message.trainerUsername()).isEqualTo("Carlos.Diaz");
        assertThat(message.trainerFirstName()).isEqualTo("Carlos");
        assertThat(message.trainerLastName()).isEqualTo("Diaz");
        assertThat(message.isActive()).isTrue();
        assertThat(message.trainingDate()).isEqualTo(LocalDate.of(2026, 10, 16));
        assertThat(message.trainingDuration()).isEqualTo(45);
        assertThat(message.actionType()).isEqualTo("DELETE");
    }

    @Test
    @DisplayName("el JSON tiene exactamente los siete campos del contrato, con isActive y la fecha como yyyy-MM-dd")
    void json_respetaElContrato() throws Exception {
        String json = mapper.writeValueAsString(WorkloadMessage.from(NOTICE));

        assertThat(mapper.readTree(json)).isEqualTo(mapper.readTree("""
                {"trainerUsername":"Carlos.Diaz","trainerFirstName":"Carlos","trainerLastName":"Diaz",
                 "isActive":true,"trainingDate":"2026-10-16","trainingDuration":45,"actionType":"DELETE"}"""));
    }

    @Test
    @DisplayName("el identificador logico del tipo es workloadUpdate")
    void typeId() {
        assertThat(WorkloadMessage.TYPE_ID).isEqualTo("workloadUpdate");
    }
}
