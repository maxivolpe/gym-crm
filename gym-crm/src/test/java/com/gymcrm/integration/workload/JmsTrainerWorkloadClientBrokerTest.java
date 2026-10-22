package com.gymcrm.integration.workload;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gymcrm.support.EmbeddedTestBroker;
import jakarta.jms.DeliveryMode;
import jakarta.jms.TextMessage;
import org.apache.activemq.ActiveMQConnectionFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.jms.connection.CachingConnectionFactory;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

import java.net.ServerSocket;
import java.time.Duration;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * El cliente JMS contra un broker ActiveMQ REAL dentro de la JVM: lo que de verdad llega a la cola (cuerpo JSON,
 * propiedades, persistencia) y como se clasifica cada falla segun lo que se sabe del aviso. Las piezas se arman con
 * los mismos metodos de {@link WorkloadMessagingConfig} que usa Spring, sin levantar el contexto.
 */
class JmsTrainerWorkloadClientBrokerTest {

    private static final String QUEUE = "trainer-workload.updates";
    private static final ObjectMapper MAPPER = Jackson2ObjectMapperBuilder.json().build();
    private static final WorkloadNotice NOTICE = new WorkloadNotice("Carlos.Diaz", "Carlos", "Diaz", true,
            LocalDate.of(2026, 10, 16), 45, WorkloadAction.ADD);

    private static EmbeddedTestBroker broker;
    private JmsTemplate reader;

    @BeforeAll
    static void startBroker() {
        broker = EmbeddedTestBroker.start();
    }

    @AfterAll
    static void stopBroker() {
        broker.close();
    }

    @BeforeEach
    void setUp() throws Exception {
        broker.delaySends(Duration.ZERO);
        reader = new JmsTemplate(connectionFactory(broker.url(), EmbeddedTestBroker.PASSWORD));
        reader.setReceiveTimeout(500);
        drain();
    }

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    private void drain() {
        while (reader.receive(QUEUE) != null) {
            // vacia la cola: cada test arranca sin mensajes de los anteriores
        }
    }

    private static ActiveMQConnectionFactory connectionFactory(String url, String password) {
        ActiveMQConnectionFactory factory = new ActiveMQConnectionFactory(url);
        factory.setUserName(EmbeddedTestBroker.USERNAME);
        factory.setPassword(password);
        return factory;
    }

    /** Arma el cliente con los mismos beans de configuracion que usa Spring. */
    private static JmsTrainerWorkloadClient client(String url, String password, Duration timeout) {
        WorkloadMessagingProperties properties = new WorkloadMessagingProperties(QUEUE, timeout);
        WorkloadMessagingConfig config = new WorkloadMessagingConfig();
        ActiveMQConnectionFactory factory = connectionFactory(url, password);
        config.workloadConnectionFactoryCustomizer(properties).customize(factory);
        JmsTemplate template = config.workloadJmsTemplate(new CachingConnectionFactory(factory),
                config.workloadMessageConverter(MAPPER));
        return new JmsTrainerWorkloadClient(template, QUEUE);
    }

    private JmsTrainerWorkloadClient client() {
        return client(broker.url(), EmbeddedTestBroker.PASSWORD, Duration.ofSeconds(3));
    }

    private TextMessage nextMessage() {
        return (TextMessage) reader.receive(QUEUE);
    }

    private static int freePort() throws Exception {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    // ---- lo que llega a la cola -----------------------------------------------------------------------------

    @Test
    @DisplayName("publica el aviso como JSON de texto con el contrato del microservicio")
    void publica_jsonConElContrato() throws Exception {
        client().send(NOTICE);

        TextMessage message = nextMessage();
        assertThat(message).as("llego un mensaje a la cola").isNotNull();
        JsonNode body = MAPPER.readTree(message.getText());
        assertThat(body.get("trainerUsername").asText()).isEqualTo("Carlos.Diaz");
        assertThat(body.get("trainerFirstName").asText()).isEqualTo("Carlos");
        assertThat(body.get("trainerLastName").asText()).isEqualTo("Diaz");
        assertThat(body.get("isActive").asBoolean()).isTrue();
        assertThat(body.get("trainingDate").asText()).isEqualTo("2026-10-16");
        assertThat(body.get("trainingDuration").asInt()).isEqualTo(45);
        assertThat(body.get("actionType").asText()).isEqualTo("ADD");
        assertThat(body.size()).as("ningun campo de mas ni de menos").isEqualTo(7);
    }

    @Test
    @DisplayName("el mensaje lleva un identificador logico de tipo, no el nombre de una clase Java")
    void publica_conTipoLogico() throws Exception {
        client().send(NOTICE);

        TextMessage message = nextMessage();
        assertThat(message.getStringProperty("_type")).isEqualTo("workloadUpdate");
        assertThat(message.getText()).doesNotContain("com.gymcrm");
    }

    @Test
    @DisplayName("es persistente (el broker lo guarda en disco) y lleva el trainer como grupo, para conservar el orden")
    void publica_persistenteYConGrupo() throws Exception {
        client().send(NOTICE);

        TextMessage message = nextMessage();
        assertThat(message.getJMSDeliveryMode()).isEqualTo(DeliveryMode.PERSISTENT);
        assertThat(message.getStringProperty("JMSXGroupID")).isEqualTo("Carlos.Diaz");
    }

    @Test
    @DisplayName("propaga el transactionId del request actual como propiedad del mensaje")
    void publica_conTransactionId() throws Exception {
        MDC.put("transactionId", "tx-123");

        client().send(NOTICE);

        assertThat(nextMessage().getStringProperty("transactionId")).isEqualTo("tx-123");
    }

    @Test
    @DisplayName("sin transactionId en el contexto no agrega la propiedad")
    void publica_sinTransactionId() throws Exception {
        client().send(NOTICE);

        assertThat(nextMessage().propertyExists("transactionId")).isFalse();
    }

    @Test
    @DisplayName("varios avisos del mismo trainer llegan en el orden en que se publicaron")
    void publica_variosEnOrden() throws Exception {
        JmsTrainerWorkloadClient client = client();
        client.send(NOTICE);
        client.send(NOTICE.inverse());

        assertThat(MAPPER.readTree(nextMessage().getText()).get("actionType").asText()).isEqualTo("ADD");
        assertThat(MAPPER.readTree(nextMessage().getText()).get("actionType").asText()).isEqualTo("DELETE");
    }

    // ---- fallas -----------------------------------------------------------------------------------------------

    @Test
    @DisplayName("si el broker esta caido (conexion rechazada) es 'no disponible': el aviso seguro no salio")
    void brokerCaido_noDisponible() throws Exception {
        JmsTrainerWorkloadClient client = client("tcp://localhost:" + freePort(), EmbeddedTestBroker.PASSWORD,
                Duration.ofSeconds(1));

        assertThatThrownBy(() -> client.send(NOTICE)).isInstanceOf(WorkloadUnavailableException.class);
    }

    @Test
    @DisplayName("un password incorrecto lo rechaza el broker: 'rechazado', y no queda nada en la cola")
    void passwordIncorrecto_rechazado() throws Exception {
        JmsTrainerWorkloadClient client = client(broker.url(), "otro-password", Duration.ofSeconds(3));

        assertThatThrownBy(() -> client.send(NOTICE)).isInstanceOf(WorkloadRejectedException.class);
        assertThat(nextMessage()).isNull();
    }

    @Test
    @DisplayName("un broker que acepta la conexion pero no contesta no cuelga el request: 'no disponible' tras el timeout")
    void brokerMudo_noDisponibleTrasElTimeout() throws Exception {
        try (ServerSocket silent = new ServerSocket(0)) {
            Thread acceptor = new Thread(() -> {
                try {
                    silent.accept();
                    Thread.sleep(10_000);
                } catch (Exception ignored) {
                    // el test cierra el socket al terminar
                }
            });
            acceptor.setDaemon(true);
            acceptor.start();
            JmsTrainerWorkloadClient client = client("tcp://localhost:" + silent.getLocalPort(),
                    EmbeddedTestBroker.PASSWORD, Duration.ofMillis(400));

            long start = System.nanoTime();
            assertThatThrownBy(() -> client.send(NOTICE)).isInstanceOf(WorkloadUnavailableException.class);

            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(5));
        }
    }

    @Test
    @DisplayName("si el broker tarda mas que el timeout en confirmar es 'timeout' (ambiguo), y el aviso termina en la cola igual")
    void brokerLento_timeoutAmbiguo() throws Exception {
        broker.delaySends(Duration.ofMillis(1500));
        JmsTrainerWorkloadClient client = client(broker.url(), EmbeddedTestBroker.PASSWORD, Duration.ofMillis(400));

        long start = System.nanoTime();
        assertThatThrownBy(() -> client.send(NOTICE)).isInstanceOf(WorkloadTimeoutException.class);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).as("no espera la demora entera del broker")
                .isLessThan(Duration.ofMillis(1400));

        // Por esto es AMBIGUO: el cliente se rindio, pero el broker termino guardando el aviso. Reintentar lo duplicaria.
        reader.setReceiveTimeout(4000);
        assertThat(nextMessage()).as("el aviso llego igual").isNotNull();
    }

    @Test
    @DisplayName("tras caerse el broker, con la conexion ya abierta, el siguiente aviso falla con una excepcion del dominio")
    void brokerSeCae_conConexionAbierta() throws Exception {
        EmbeddedTestBroker temporary = EmbeddedTestBroker.start();
        JmsTrainerWorkloadClient client = client(temporary.url(), EmbeddedTestBroker.PASSWORD, Duration.ofSeconds(1));
        client.send(NOTICE);
        temporary.close();

        assertThatThrownBy(() -> client.send(NOTICE)).isInstanceOf(WorkloadServiceException.class);
        // Y los siguientes siguen fallando limpiamente (ya sin conexion: el aviso seguro no sale).
        assertThatThrownBy(() -> client.send(NOTICE)).isInstanceOf(WorkloadUnavailableException.class);
    }

}
