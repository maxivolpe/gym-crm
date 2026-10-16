package com.gymcrm.integration.workload;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThatCode;

class DisabledTrainerWorkloadClientTest {

    @Test
    @DisplayName("con la integracion apagada, avisar no hace nada ni falla")
    void send_noHaceNada() {
        WorkloadNotice notice = new WorkloadNotice("Carlos.Diaz", "Carlos", "Diaz", true, LocalDate.of(2026, 10, 16),
                60, WorkloadAction.ADD);

        assertThatCode(() -> new DisabledTrainerWorkloadClient().send(notice)).doesNotThrowAnyException();
    }
}
