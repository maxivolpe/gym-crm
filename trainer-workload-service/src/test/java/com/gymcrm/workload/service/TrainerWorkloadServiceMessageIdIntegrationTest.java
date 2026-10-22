package com.gymcrm.workload.service;

import com.gymcrm.workload.domain.ActionType;
import com.gymcrm.workload.dto.WorkloadUpdateRequest;
import com.gymcrm.workload.repository.ProcessedMessageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * La idempotencia por mensaje con la base H2 real: ActiveMQ entrega AL MENOS UNA VEZ, asi que el mismo mensaje puede
 * llegar dos veces y las horas no pueden contarse dos veces.
 */
@SpringBootTest
class TrainerWorkloadServiceMessageIdIntegrationTest {

    private static final LocalDate OCT_16 = LocalDate.of(2026, 10, 16);

    @Autowired
    private TrainerWorkloadService service;
    @Autowired
    private ProcessedMessageRepository processedMessages;

    private String username;

    @BeforeEach
    void setUp() {
        username = "trainer." + UUID.randomUUID();
    }

    private WorkloadUpdateRequest request(ActionType action, int minutes) {
        return new WorkloadUpdateRequest(username, "John", "Doe", true, OCT_16, minutes, action);
    }

    private int octoberMinutes() {
        return service.getMonthlyWorkload(username, 2026, 10).trainingSummaryDuration();
    }

    private static String messageId() {
        return "ID:test-" + UUID.randomUUID();
    }

    @Test
    @DisplayName("el mismo mensaje entregado dos veces se aplica una sola vez")
    void mismoMensajeDosVeces_seAplicaUnaVez() {
        String id = messageId();

        service.updateWorkload(request(ActionType.ADD, 60), id);
        service.updateWorkload(request(ActionType.ADD, 60), id);

        assertThat(octoberMinutes()).isEqualTo(60);
        assertThat(processedMessages.existsById(id)).isTrue();
    }

    @Test
    @DisplayName("dos mensajes DISTINTOS con el mismo contenido son dos avisos: se aplican los dos")
    void mensajesDistintos_seAplicanLosDos() {
        service.updateWorkload(request(ActionType.ADD, 60), messageId());
        service.updateWorkload(request(ActionType.ADD, 60), messageId());

        assertThat(octoberMinutes()).isEqualTo(120);
    }

    @Test
    @DisplayName("un DELETE repetido tampoco resta dos veces")
    void deleteRepetido_noRestaDosVeces() {
        service.updateWorkload(request(ActionType.ADD, 100), messageId());
        String deleteId = messageId();

        service.updateWorkload(request(ActionType.DELETE, 30), deleteId);
        service.updateWorkload(request(ActionType.DELETE, 30), deleteId);

        assertThat(octoberMinutes()).isEqualTo(70);
    }

    @Test
    @DisplayName("la misma entrega repetida desde varios hilos a la vez (trainer nuevo) se aplica una sola vez")
    void entregaRepetidaEnParalelo_seAplicaUnaVez() throws Exception {
        String id = messageId();
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> results = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    service.updateWorkload(request(ActionType.ADD, 45), id);
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> result : results) {
                result.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(octoberMinutes()).isEqualTo(45);
    }
}
