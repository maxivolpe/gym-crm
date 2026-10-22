package com.gymcrm.workload.messaging;

import com.gymcrm.workload.messaging.WorkloadMessagingProperties.Redelivery;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkloadMessagingPropertiesTest {

    private static final Redelivery REDELIVERY = new Redelivery(3, Duration.ofMillis(500), 2, Duration.ofSeconds(10));

    private static WorkloadMessagingProperties properties(String queue, String dlq, int consumers, int prefetch) {
        return new WorkloadMessagingProperties(queue, dlq, consumers, prefetch, REDELIVERY);
    }

    @Test
    @DisplayName("conserva los valores recibidos")
    void valoresValidos() {
        WorkloadMessagingProperties properties = properties("cola", "DLQ.cola", 4, 7);

        assertThat(properties.queue()).isEqualTo("cola");
        assertThat(properties.deadLetterQueue()).isEqualTo("DLQ.cola");
        assertThat(properties.consumers()).isEqualTo(4);
        assertThat(properties.prefetch()).isEqualTo(7);
        assertThat(properties.redelivery()).isEqualTo(REDELIVERY);
    }

    @Test
    @DisplayName("las colas no pueden estar vacias")
    void colasVacias_seRechazan() {
        assertThatThrownBy(() -> properties(" ", "DLQ.x", 1, 1)).hasMessageContaining("queue");
        assertThatThrownBy(() -> properties(null, "DLQ.x", 1, 1)).hasMessageContaining("queue");
        assertThatThrownBy(() -> properties("x", "", 1, 1)).hasMessageContaining("dead-letter-queue");
        assertThatThrownBy(() -> properties("x", null, 1, 1)).hasMessageContaining("dead-letter-queue");
    }

    @Test
    @DisplayName("la DLQ no puede ser la misma cola: un mensaje invalido se leeria otra vez, para siempre")
    void dlqIgualALaCola_seRechaza() {
        assertThatThrownBy(() -> properties("misma", "misma", 1, 1)).hasMessageContaining("no puede ser la misma");
    }

    @Test
    @DisplayName("hace falta al menos un consumidor y un mensaje de prefetch")
    void consumidoresYPrefetch_minimos() {
        assertThatThrownBy(() -> properties("x", "DLQ.x", 0, 1)).hasMessageContaining("consumers");
        assertThatThrownBy(() -> properties("x", "DLQ.x", 1, 0)).hasMessageContaining("prefetch");
    }

    @Test
    @DisplayName("la politica de reintentos se valida: sin negativos, multiplicador >= 1 y tope >= espera inicial")
    void redelivery_seValida() {
        assertThatThrownBy(() -> new Redelivery(-1, Duration.ZERO, 2, Duration.ofSeconds(1)))
                .hasMessageContaining("maximum-redeliveries");
        assertThatThrownBy(() -> new Redelivery(1, Duration.ofMillis(-1), 2, Duration.ofSeconds(1)))
                .hasMessageContaining("initial-delay");
        assertThatThrownBy(() -> new Redelivery(1, null, 2, Duration.ofSeconds(1)))
                .hasMessageContaining("initial-delay");
        assertThatThrownBy(() -> new Redelivery(1, Duration.ZERO, 0.5, Duration.ofSeconds(1)))
                .hasMessageContaining("back-off-multiplier");
        assertThatThrownBy(() -> new Redelivery(1, Duration.ofSeconds(5), 2, Duration.ofSeconds(1)))
                .hasMessageContaining("maximum-delay");
        assertThatThrownBy(() -> new Redelivery(1, Duration.ZERO, 2, null)).hasMessageContaining("maximum-delay");
    }

    @Test
    @DisplayName("cero reintentos es valido: el primer fallo manda el mensaje a la DLQ")
    void ceroReintentos_esValido() {
        assertThat(new Redelivery(0, Duration.ZERO, 1, Duration.ZERO).maximumRedeliveries()).isZero();
    }
}
