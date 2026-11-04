package com.gymcrm.testsupport.broker;

import com.gymcrm.testsupport.queue.QueueMessage;
import com.gymcrm.testsupport.queue.QueueProbe;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jms.JmsException;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Las piezas de apoyo tambien se prueban: si el broker de prueba mintiera, los escenarios mentirian con el. */
class EmbeddedTestBrokerTest {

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

    private static String queue() {
        return "test." + UUID.randomUUID();
    }

    @Test
    void lo_que_se_publica_se_lee_con_su_cuerpo_y_sus_propiedades() {
        String queue = queue();

        probe.publish(queue, "{\"hola\":1}", Map.of("_type", "workloadUpdate", "JMSXGroupID", "Ana.Lopez"));
        QueueMessage received = probe.next(queue, Duration.ofSeconds(5)).orElseThrow();

        assertThat(received.body()).isEqualTo("{\"hola\":1}");
        assertThat(received.property("_type")).isEqualTo("workloadUpdate");
        assertThat(received.property("JMSXGroupID")).isEqualTo("Ana.Lopez");
        assertThat(received.property(QueueMessage.MESSAGE_ID)).startsWith("ID:");
    }

    @Test
    void drain_devuelve_todo_en_orden_y_deja_la_cola_vacia() {
        String queue = queue();
        probe.publish(queue, "uno", Map.of());
        probe.publish(queue, "dos", Map.of());

        assertThat(probe.depth(queue)).isEqualTo(2);
        List<QueueMessage> drained = probe.drain(queue);

        assertThat(drained).extracting(QueueMessage::body).containsExactly("uno", "dos");
        assertThat(probe.depth(queue)).isZero();
    }

    @Test
    void next_en_una_cola_vacia_espera_y_devuelve_vacio() {
        assertThat(probe.next(queue(), Duration.ofMillis(200))).isEmpty();
    }

    @Test
    void sin_el_password_correcto_el_broker_rechaza_la_conexion() {
        try (QueueProbe intruder = new QueueProbe(broker.url(), EmbeddedTestBroker.USERNAME, "otro-password")) {
            assertThatThrownBy(() -> intruder.publish(queue(), "x", Map.of())).isInstanceOf(JmsException.class);
        }
    }

    @Test
    void con_el_broker_apagado_no_se_puede_publicar_y_al_volver_en_el_mismo_puerto_si() {
        EmbeddedTestBroker own = EmbeddedTestBroker.start();
        try (QueueProbe ownProbe = new QueueProbe(own.url(), EmbeddedTestBroker.USERNAME, EmbeddedTestBroker.PASSWORD)) {
            String url = own.url();
            own.stop();
            assertThatThrownBy(() -> ownProbe.publish(queue(), "x", Map.of())).isInstanceOf(JmsException.class);

            own.restart();
            String queue = queue();
            ownProbe.publish(queue, "volvio", Map.of());

            assertThat(own.url()).isEqualTo(url);
            assertThat(ownProbe.next(queue, Duration.ofSeconds(5))).get().extracting(QueueMessage::body)
                    .isEqualTo("volvio");
        } finally {
            own.close();
        }
    }

    @Test
    void con_el_retardo_activado_cada_envio_tarda_y_sin_el_vuelve_a_ser_inmediato() {
        String queue = queue();
        broker.delaySends(Duration.ofMillis(400));
        try {
            long start = System.nanoTime();
            probe.publish(queue, "lento", Map.of());
            assertThat(Duration.ofNanos(System.nanoTime() - start)).isGreaterThanOrEqualTo(Duration.ofMillis(400));
        } finally {
            broker.delaySends(Duration.ZERO);
        }
        long start = System.nanoTime();
        probe.publish(queue, "rapido", Map.of());
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofMillis(400));
    }
}
