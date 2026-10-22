package com.gymcrm.broker;

import jakarta.jms.JMSSecurityException;
import org.apache.activemq.ActiveMQConnectionFactory;
import org.apache.activemq.broker.BrokerService;
import org.apache.activemq.command.ActiveMQDestination;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Levanta el broker REAL (un ActiveMQ en esta JVM, en un puerto libre) con la configuracion de la aplicacion y
 * lo usa con un cliente JMS. Prueba lo que el broker promete a los servicios: autenticacion, entrega y DLQ.
 */
@SpringBootTest
class BrokerIntegrationTest {

    private static final String QUEUE = "trainer-workload.updates";
    private static final String DEAD_LETTER_QUEUE = "DLQ.trainer-workload.updates";

    @Autowired
    private BrokerService broker;

    private String url;

    @BeforeEach
    void connect() throws Exception {
        url = BrokerTestClient.urlOf(broker);
    }

    private ActiveMQConnectionFactory authenticated() {
        return BrokerTestClient.factory(url, "gymcrm", "test-only-broker-password");
    }

    @Test
    @DisplayName("el broker arranca con las colas configuradas y sus DLQ ya creadas")
    void arranque_creaLasColasYSusDlq() throws Exception {
        var destinations = broker.getBroker().getDestinationMap().keySet();

        assertThat(destinations).extracting(ActiveMQDestination::getPhysicalName)
                .contains(QUEUE, DEAD_LETTER_QUEUE);
    }

    @Test
    @DisplayName("un mensaje publicado con credenciales validas lo retira un consumidor")
    void conCredencialesValidas_elMensajeLlega() throws Exception {
        BrokerTestClient.send(authenticated(), QUEUE, "{\"hola\":\"mundo\"}");

        assertThat(BrokerTestClient.receive(authenticated(), QUEUE, 2000)).isEqualTo("{\"hola\":\"mundo\"}");
    }

    @Test
    @DisplayName("un password incorrecto se rechaza")
    void passwordIncorrecto_seRechaza() {
        ActiveMQConnectionFactory wrong = BrokerTestClient.factory(url, "gymcrm", "otro-password");

        assertThatThrownBy(() -> BrokerTestClient.send(wrong, QUEUE, "x")).isInstanceOf(JMSSecurityException.class);
    }

    @Test
    @DisplayName("un usuario inexistente se rechaza")
    void usuarioInexistente_seRechaza() {
        ActiveMQConnectionFactory unknown = BrokerTestClient.factory(url, "intruso", "test-only-broker-password");

        assertThatThrownBy(() -> BrokerTestClient.send(unknown, QUEUE, "x")).isInstanceOf(JMSSecurityException.class);
    }

    @Test
    @DisplayName("sin credenciales (acceso anonimo) se rechaza")
    void sinCredenciales_seRechaza() {
        ActiveMQConnectionFactory anonymous = new ActiveMQConnectionFactory(url);

        assertThatThrownBy(() -> BrokerTestClient.send(anonymous, QUEUE, "x")).isInstanceOf(JMSSecurityException.class);
    }

    @Test
    @DisplayName("un mensaje que el consumidor no logra procesar termina en DLQ.<cola>, no se pierde ni traba la cola")
    void mensajeQueFalla_terminaEnSuDlq() throws Exception {
        BrokerTestClient.send(authenticated(), QUEUE, "{\"envenenado\":true}");

        BrokerTestClient.failToProcess(authenticated(), QUEUE, 2);

        assertThat(BrokerTestClient.receive(authenticated(), QUEUE, 500)).as("la cola principal queda libre").isNull();
        assertThat(BrokerTestClient.receive(authenticated(), DEAD_LETTER_QUEUE, 2000))
                .as("el mensaje esta en la DLQ de esa cola").isEqualTo("{\"envenenado\":true}");
    }

    @Test
    @DisplayName("la DLQ es una por cola: un fallo en otra cola no aparece en la DLQ de trainer-workload")
    void dlqEsIndividualPorCola() throws Exception {
        BrokerTestClient.send(authenticated(), "otra.cola", "{\"otro\":1}");

        BrokerTestClient.failToProcess(authenticated(), "otra.cola", 0);

        assertThat(BrokerTestClient.receive(authenticated(), "DLQ.otra.cola", 2000)).isEqualTo("{\"otro\":1}");
        assertThat(BrokerTestClient.receive(authenticated(), DEAD_LETTER_QUEUE, 300)).isNull();
        assertThat(broker.getBroker().getDestinationMap().keySet())
                .extracting(ActiveMQDestination::getPhysicalName).doesNotContain("DLQ.DLQ.otra.cola");
    }
}
