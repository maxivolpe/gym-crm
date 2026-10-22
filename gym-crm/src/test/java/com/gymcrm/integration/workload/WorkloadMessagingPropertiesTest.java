package com.gymcrm.integration.workload;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkloadMessagingPropertiesTest {

    @Test
    @DisplayName("conserva la cola y el timeout recibidos")
    void valoresValidos() {
        WorkloadMessagingProperties properties = new WorkloadMessagingProperties("mi.cola", Duration.ofSeconds(2));

        assertThat(properties.queue()).isEqualTo("mi.cola");
        assertThat(properties.sendTimeout()).isEqualTo(Duration.ofSeconds(2));
    }

    @Test
    @DisplayName("la cola no puede estar vacia")
    void colaVacia_seRechaza() {
        assertThatThrownBy(() -> new WorkloadMessagingProperties(" ", Duration.ofSeconds(1)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("queue");
        assertThatThrownBy(() -> new WorkloadMessagingProperties(null, Duration.ofSeconds(1)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("queue");
    }

    @Test
    @DisplayName("el timeout debe ser positivo: con 0 el cliente de ActiveMQ esperaria sin limite")
    void timeoutNoPositivo_seRechaza() {
        assertThatThrownBy(() -> new WorkloadMessagingProperties("q", Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("send-timeout");
        assertThatThrownBy(() -> new WorkloadMessagingProperties("q", Duration.ofSeconds(-1)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("send-timeout");
        assertThatThrownBy(() -> new WorkloadMessagingProperties("q", null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("send-timeout");
    }
}
