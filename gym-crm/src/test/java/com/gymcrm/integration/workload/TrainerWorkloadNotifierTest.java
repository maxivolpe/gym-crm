package com.gymcrm.integration.workload;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * La semantica estricta con una transaccion REAL (DataSourceTransactionManager sobre H2): que se compensa, en
 * que orden y que NO se compensa. El microservicio es un cliente falso que anota cada llamada y puede fallar
 * en la N-esima.
 */
class TrainerWorkloadNotifierTest {

    private static final WorkloadNotice N1 = notice("Carlos.Diaz", LocalDate.of(2026, 10, 16), 30);
    private static final WorkloadNotice N2 = notice("Carlos.Diaz", LocalDate.of(2026, 11, 2), 45);
    private static final WorkloadNotice N3 = notice("Marta.Gil", LocalDate.of(2026, 12, 9), 60);

    private final RecordingClient client = new RecordingClient();
    private final TrainerWorkloadNotifier notifier = new TrainerWorkloadNotifier(client);
    private final TransactionTemplate transaction = new TransactionTemplate(new DataSourceTransactionManager(
            new DriverManagerDataSource("jdbc:h2:mem:notifier-test;DB_CLOSE_DELAY=-1", "sa", "")));

    private static WorkloadNotice notice(String trainer, LocalDate date, int minutes) {
        return new WorkloadNotice(trainer, "Nombre", "Apellido", true, date, minutes, WorkloadAction.DELETE);
    }

    /** Cliente falso: anota cada aviso y puede fallar en una llamada concreta (contando desde 1). */
    private static final class RecordingClient implements TrainerWorkloadClient {
        private final List<WorkloadNotice> calls = new ArrayList<>();
        private final Map<Integer, RuntimeException> failures = new HashMap<>();

        void failOnCall(int callNumber, RuntimeException error) {
            failures.put(callNumber, error);
        }

        @Override
        public void send(WorkloadNotice notice) {
            calls.add(notice);
            RuntimeException error = failures.get(calls.size());
            if (error != null) {
                throw error;
            }
        }
    }

    @Test
    @DisplayName("si la transaccion se confirma, se entrega todo y no se compensa nada")
    void commit_noCompensa() {
        transaction.executeWithoutResult(status -> notifier.send(List.of(N1, N2)));

        assertThat(client.calls).containsExactly(N1, N2);
    }

    @Test
    @DisplayName("si falla el tercer aviso, los dos entregados se compensan en orden inverso y el que fallo no")
    void fallaElTercero_compensaLosDosPrimerosAlReves() {
        WorkloadUnavailableException failure = new WorkloadUnavailableException("caido", null);
        client.failOnCall(3, failure);

        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> notifier.send(List.of(N1, N2, N3))))
                .isSameAs(failure);

        assertThat(client.calls).containsExactly(N1, N2, N3, N2.inverse(), N1.inverse());
    }

    @Test
    @DisplayName("un timeout es ambiguo: no se compensa el aviso que dio timeout, solo los confirmados")
    void timeout_noCompensaElAmbiguo() {
        client.failOnCall(2, new WorkloadTimeoutException("sin respuesta", null));

        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> notifier.send(List.of(N1, N2, N3))))
                .isInstanceOf(WorkloadTimeoutException.class);

        assertThat(client.calls).containsExactly(N1, N2, N1.inverse());
    }

    @Test
    @DisplayName("si el rollback viene DESPUES de entregar todo (p. ej. falla otra cosa), tambien se compensa todo")
    void rollbackPosterior_compensaTodo() {
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            notifier.send(List.of(N1, N2));
            throw new IllegalStateException("fallo posterior al aviso");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(client.calls).containsExactly(N1, N2, N2.inverse(), N1.inverse());
    }

    @Test
    @DisplayName("un rollback pedido sin excepcion (setRollbackOnly) tambien compensa")
    void rollbackOnly_compensa() {
        transaction.executeWithoutResult(status -> {
            notifier.send(List.of(N1));
            status.setRollbackOnly();
        });

        assertThat(client.calls).containsExactly(N1, N1.inverse());
    }

    @Test
    @DisplayName("si una compensacion falla, sigue con las demas y la excepcion que sale es la ORIGINAL")
    void falloEnLaCompensacion_noTapaElErrorOriginalYSigue() {
        WorkloadUnavailableException original = new WorkloadUnavailableException("caido", null);
        client.failOnCall(3, original);
        client.failOnCall(4, new WorkloadUnavailableException("sigue caido", null));   // compensar N2 falla

        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> notifier.send(List.of(N1, N2, N3))))
                .isSameAs(original);

        assertThat(client.calls).as("igual intenta compensar N1").containsExactly(N1, N2, N3, N2.inverse(), N1.inverse());
    }

    @Test
    @DisplayName("sin transaccion no habra rollback que dispare nada: si falla, compensa al instante")
    void sinTransaccion_siFalla_compensaAlInstante() {
        client.failOnCall(2, new WorkloadUnavailableException("caido", null));

        assertThatThrownBy(() -> notifier.send(List.of(N1, N2)))
                .isInstanceOf(WorkloadUnavailableException.class);

        assertThat(client.calls).containsExactly(N1, N2, N1.inverse());
    }

    @Test
    @DisplayName("sin transaccion y sin fallas, solo entrega")
    void sinTransaccion_siSaleBien_noCompensa() {
        notifier.send(List.of(N1, N2));

        assertThat(client.calls).containsExactly(N1, N2);
    }

    @Test
    @DisplayName("una lista vacia no llama a nadie (borrar un trainee sin trainings)")
    void listaVacia_noHaceNada() {
        transaction.executeWithoutResult(status -> notifier.send(List.of()));

        assertThat(client.calls).isEmpty();
    }

    @Test
    @DisplayName("el aviso inverso de uno de borrado es uno de alta, con los mismos datos")
    void inverse_cambiaSoloLaAccion() {
        WorkloadNotice undo = N1.inverse();

        assertThat(undo.action()).isEqualTo(WorkloadAction.ADD);
        assertThat(undo.trainerUsername()).isEqualTo(N1.trainerUsername());
        assertThat(undo.trainingDate()).isEqualTo(N1.trainingDate());
        assertThat(undo.durationMinutes()).isEqualTo(N1.durationMinutes());
        assertThat(undo.inverse()).isEqualTo(N1);
    }
}
