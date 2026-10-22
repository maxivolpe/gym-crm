package com.gymcrm.broker;

import org.apache.activemq.ActiveMQConnectionFactory;
import org.apache.activemq.broker.BrokerService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Con persistencia activada, un aviso que el broker ya acepto sobrevive a su reinicio: es lo que permite que
 * gym-crm publique aunque trainer-workload-service este caido y el broker se haya reiniciado en el medio.
 */
class BrokerPersistenceTest {

    private static final String QUEUE = "trainer-workload.updates";

    private static BrokerProperties properties(Path dataDirectory) {
        return new BrokerProperties("persistence-test", "localhost", 0, true, dataDirectory.toString(),
                List.of(QUEUE), "gymcrm", "persistence-test-password", false);
    }

    private static BrokerService start(BrokerProperties properties) throws Exception {
        // Sin Spring de por medio, el initMethod ("start") no se ejecuta solo: se llama a mano.
        BrokerService broker = new BrokerConfig().brokerService(properties);
        broker.start();
        return broker;
    }

    @Test
    @DisplayName("un mensaje sin consumir sigue ahi despues de reiniciar el broker")
    void mensajePersistente_sobreviveAlReinicio(@TempDir Path dataDirectory) throws Exception {
        BrokerProperties properties = properties(dataDirectory);

        BrokerService first = start(properties);
        try {
            ActiveMQConnectionFactory factory = BrokerTestClient.factory(BrokerTestClient.urlOf(first), "gymcrm",
                    "persistence-test-password");
            BrokerTestClient.send(factory, QUEUE, "{\"sobrevive\":true}");
        } finally {
            first.stop();
            first.waitUntilStopped();
        }

        BrokerService second = start(properties);
        try {
            ActiveMQConnectionFactory factory = BrokerTestClient.factory(BrokerTestClient.urlOf(second), "gymcrm",
                    "persistence-test-password");
            assertThat(BrokerTestClient.receive(factory, QUEUE, 2000)).isEqualTo("{\"sobrevive\":true}");
        } finally {
            second.stop();
            second.waitUntilStopped();
        }
    }
}
