package com.gymcrm.workload.service;

import com.gymcrm.workload.domain.ActionType;
import com.gymcrm.workload.dto.TrainerWorkloadResponse;
import com.gymcrm.workload.dto.TrainerWorkloadResponse.MonthWorkload;
import com.gymcrm.workload.dto.WorkloadUpdateRequest;
import com.gymcrm.workload.exception.TrainerWorkloadNotFoundException;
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
import java.util.function.IntConsumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * El servicio con la base H2 real: calculos, y sobre todo CONCURRENCIA. Cada test usa un trainer con
 * un username unico, asi que comparten la base sin pisarse y no dependen del orden de ejecucion.
 */
@SpringBootTest
class TrainerWorkloadServiceIntegrationTest {

    private static final LocalDate OCT_16 = LocalDate.of(2026, 10, 16);
    private static final LocalDate OCT_30 = LocalDate.of(2026, 10, 30);
    private static final LocalDate NOV_02 = LocalDate.of(2026, 11, 2);

    @Autowired
    private TrainerWorkloadService service;

    private String username;

    @BeforeEach
    void setUp() {
        username = "trainer." + UUID.randomUUID();
    }

    @Test
    @DisplayName("un ADD crea el trainer con las horas de su mes")
    void add_creaElTrainerConSuMes() {
        service.updateWorkload(notice(ActionType.ADD, OCT_16, 60));

        TrainerWorkloadResponse response = service.getWorkload(username);

        assertThat(response.trainerUsername()).isEqualTo(username);
        assertThat(response.trainerFirstName()).isEqualTo("John");
        assertThat(response.trainerStatus()).isTrue();
        assertThat(response.years()).hasSize(1);
        assertThat(response.years().get(0).year()).isEqualTo(2026);
        assertThat(response.years().get(0).months()).containsExactly(new MonthWorkload(10, 60));
    }

    @Test
    @DisplayName("varios ADD del mismo mes se acumulan y los de otro mes van aparte")
    void add_acumulaPorMes() {
        service.updateWorkload(notice(ActionType.ADD, OCT_16, 60));
        service.updateWorkload(notice(ActionType.ADD, OCT_30, 30));
        service.updateWorkload(notice(ActionType.ADD, NOV_02, 45));

        assertThat(minutesOf(2026, 10)).isEqualTo(90);
        assertThat(minutesOf(2026, 11)).isEqualTo(45);
        assertThat(service.getWorkload(username).years().get(0).months())
                .containsExactly(new MonthWorkload(10, 90), new MonthWorkload(11, 45));
    }

    @Test
    @DisplayName("un DELETE resta la duracion del mes del training")
    void delete_restaDelMes() {
        service.updateWorkload(notice(ActionType.ADD, OCT_16, 90));

        service.updateWorkload(notice(ActionType.DELETE, OCT_30, 30));

        assertThat(minutesOf(2026, 10)).isEqualTo(60);
    }

    @Test
    @DisplayName("si un DELETE deja el mes en cero, el mes desaparece del resumen pero el trainer queda")
    void delete_hastaCero_quitaElMes() {
        service.updateWorkload(notice(ActionType.ADD, OCT_16, 60));

        service.updateWorkload(notice(ActionType.DELETE, OCT_16, 60));

        assertThat(service.getWorkload(username).years()).isEmpty();
        assertThat(minutesOf(2026, 10)).isZero();
    }

    @Test
    @DisplayName("un DELETE de mas no deja el mes en negativo ni falla")
    void delete_deMas_dejaCero() {
        service.updateWorkload(notice(ActionType.ADD, OCT_16, 30));

        service.updateWorkload(notice(ActionType.DELETE, OCT_16, 100));

        assertThat(minutesOf(2026, 10)).isZero();
    }

    @Test
    @DisplayName("un DELETE de un trainer desconocido se ignora y no crea nada")
    void delete_deTrainerDesconocido_noCreaNada() {
        service.updateWorkload(notice(ActionType.DELETE, OCT_16, 60));

        assertThatThrownBy(() -> service.getWorkload(username))
                .isInstanceOf(TrainerWorkloadNotFoundException.class);
    }

    @Test
    @DisplayName("el ultimo aviso manda: se actualizan nombre y estado del trainer")
    void ultimoAviso_actualizaLosDatosDelTrainer() {
        service.updateWorkload(notice(ActionType.ADD, OCT_16, 60));
        service.updateWorkload(new WorkloadUpdateRequest(username, "Johnny", "Smith", false, OCT_16, 10,
                ActionType.ADD));

        TrainerWorkloadResponse response = service.getWorkload(username);

        assertThat(response.trainerFirstName()).isEqualTo("Johnny");
        assertThat(response.trainerLastName()).isEqualTo("Smith");
        assertThat(response.trainerStatus()).isFalse();
        assertThat(minutesOf(2026, 10)).isEqualTo(70);
    }

    @Test
    @DisplayName("un mes sin entrenamientos da 0 y un trainer desconocido da NotFound")
    void consultaMensual_mesSinHorasYTrainerDesconocido() {
        service.updateWorkload(notice(ActionType.ADD, OCT_16, 60));

        assertThat(minutesOf(2027, 3)).isZero();
        assertThatThrownBy(() -> service.getMonthlyWorkload("Nadie.Existe", 2026, 10))
                .isInstanceOf(TrainerWorkloadNotFoundException.class);
    }

    /**
     * Es la carrera mas delicada: el trainer NO existe todavia, asi que no hay fila que bloquear. Los
     * avisos se reparten en DOS meses porque asi se detecto un bug real (minutos perdidos en silencio
     * cuando dos hilos creaban al mismo trainer con meses distintos). Se repite en varias rondas, cada
     * una con un trainer nuevo, porque una carrera puede salir bien por suerte.
     */
    @Test
    @DisplayName("avisos simultaneos de un trainer NUEVO, en dos meses, no pierden ni duplican minutos")
    void avisosSimultaneos_deUnTrainerNuevo_noPierdenMinutos() throws Exception {
        int rounds = 10;
        int notices = 24;
        for (int round = 0; round < rounds; round++) {
            username = "trainer." + UUID.randomUUID();

            runConcurrently(notices, n -> service.updateWorkload(
                    notice(ActionType.ADD, n % 2 == 0 ? OCT_16 : NOV_02, 10)));

            assertThat(minutesOf(2026, 10)).as("octubre, ronda %d", round).isEqualTo(notices / 2 * 10);
            assertThat(minutesOf(2026, 11)).as("noviembre, ronda %d", round).isEqualTo(notices / 2 * 10);
        }
    }

    @Test
    @DisplayName("ADD y DELETE simultaneos sobre el mismo trainer dejan el total exacto")
    void addYDeleteSimultaneos_dejanElTotalExacto() throws Exception {
        service.updateWorkload(notice(ActionType.ADD, OCT_16, 1000));

        // Los pares (ADD, DELETE) se compensan entre si: el total tiene que volver a 1000.
        runConcurrently(20, n -> service.updateWorkload(
                notice(n % 2 == 0 ? ActionType.ADD : ActionType.DELETE, OCT_16, 10)));

        assertThat(minutesOf(2026, 10)).isEqualTo(1000);
    }

    private int minutesOf(int year, int month) {
        return service.getMonthlyWorkload(username, year, month).trainingSummaryDuration();
    }

    private WorkloadUpdateRequest notice(ActionType action, LocalDate date, int minutes) {
        return new WorkloadUpdateRequest(username, "John", "Doe", true, date, minutes, action);
    }

    /** Lanza {@code tasks} hilos que arrancan EXACTAMENTE a la vez y propaga cualquier excepcion que tiren. */
    private static void runConcurrently(int tasks, IntConsumer task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks);
        CountDownLatch ready = new CountDownLatch(tasks);
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < tasks; i++) {
                int n = i;
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    task.accept(n);
                    return null;
                }));
            }
            ready.await();
            go.countDown();
            for (Future<?> future : futures) {
                future.get(60, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
