package com.gymcrm.testsupport.queue;

import com.gymcrm.testsupport.broker.EmbeddedTestBroker;
import org.awaitility.core.ConditionTimeoutException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** La cola de mensajes muertos vista por UN escenario: solo ve los suyos, los acumula y espera a los que todavia no llegaron. */
class DeadLettersTest {

    private static final String OWNER = "transactionId";

    private static EmbeddedTestBroker broker;
    private static QueueProbe probe;

    @BeforeAll
    static void startBroker() {
        broker = EmbeddedTestBroker.start();
        probe = new QueueProbe(broker.url(), EmbeddedTestBroker.USERNAME, EmbeddedTestBroker.PASSWORD);
    }

    @AfterAll
    static void stopBroker() {
        probe.close();
        broker.close();
    }

    private static String newQueue() {
        return "test.dlq." + UUID.randomUUID();
    }

    private static DeadLetters watching(String queue, String owner, Duration patience) {
        return new DeadLetters(probe, queue, OWNER, owner, patience);
    }

    @Test
    void cada_escenario_ve_solo_los_mensajes_que_llevan_su_id() {
        String queue = newQueue();
        probe.publish(queue, "mio", Map.of(OWNER, "escenario-a"));
        probe.publish(queue, "ajeno", Map.of(OWNER, "escenario-b"));

        DeadLetters a = watching(queue, "escenario-a", Duration.ofSeconds(5));

        assertThat(a.mine()).extracting(QueueMessage::body).containsExactly("mio");
    }

    @Test
    void lo_que_ya_se_vio_se_acumula_aunque_la_cola_ya_este_vacia() {
        String queue = newQueue();
        DeadLetters a = watching(queue, "a", Duration.ofSeconds(5));
        probe.publish(queue, "uno", Map.of(OWNER, "a"));
        assertThat(a.mine()).hasSize(1);

        probe.publish(queue, "dos", Map.of(OWNER, "a"));

        assertThat(a.mine()).extracting(QueueMessage::body).containsExactly("uno", "dos");
    }

    @Test
    void latest_devuelve_el_ultimo_mensaje_del_escenario() {
        String queue = newQueue();
        probe.publish(queue, "primero", Map.of(OWNER, "a"));
        probe.publish(queue, "segundo", Map.of(OWNER, "a"));

        assertThat(watching(queue, "a", Duration.ofSeconds(5)).latest().body()).isEqualTo("segundo");
    }

    @Test
    void espera_a_un_mensaje_que_llega_despues_de_preguntar() throws InterruptedException {
        String queue = newQueue();
        DeadLetters a = watching(queue, "a", Duration.ofSeconds(10));
        Thread late = new Thread(() -> {
            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            probe.publish(queue, "tardio", Map.of(OWNER, "a"));
        });

        late.start();
        QueueMessage message = a.latest();
        late.join();

        assertThat(message.body()).isEqualTo("tardio");
    }

    @Test
    void si_el_mensaje_no_llega_en_el_plazo_el_test_falla() {
        DeadLetters a = watching(newQueue(), "a", Duration.ofMillis(600));

        assertThatThrownBy(() -> a.awaitAtLeast(1)).isInstanceOf(ConditionTimeoutException.class);
    }

    @Test
    void pedir_cero_mensajes_no_espera_y_el_nombre_de_la_cola_se_informa() {
        String queue = newQueue();
        DeadLetters a = watching(queue, "a", Duration.ofMillis(600));

        a.awaitAtLeast(0);

        assertThat(a.mine()).isEmpty();
        assertThat(a.queue()).isEqualTo(queue);
    }
}
