package com.gymcrm.workload.messaging;

import com.gymcrm.workload.dto.WorkloadUpdateRequest;
import com.gymcrm.workload.exception.TrainerWorkloadNotFoundException;
import com.gymcrm.workload.repository.ProcessedMessageRepository;
import com.gymcrm.workload.service.TrainerWorkloadService;
import com.gymcrm.workload.support.EmbeddedTestBroker;
import jakarta.jms.ConnectionFactory;
import jakarta.jms.TextMessage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jms.config.JmsListenerEndpointRegistry;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.jms.listener.DefaultMessageListenerContainer;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * El consumidor completo dentro de Spring, contra un broker ActiveMQ REAL dentro de la JVM: se publican mensajes
 * como lo hace gym-crm y se verifica que pasa con las horas, con la cola y con la DLQ. Cubre los criterios de
 * mensajeria: mensajes invalidos a la DLQ, reintentos de las fallas pasajeras, escalado con varios consumidores sin
 * perder el orden por trainer, y que un mensaje reentregado no cuente dos veces.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:consumerit;DB_CLOSE_DELAY=-1",
        "gymcrm.workload.messaging.enabled=true",
        "gymcrm.workload.messaging.consumers=3",
        "gymcrm.workload.messaging.redelivery.maximum-redeliveries=2",
        "gymcrm.workload.messaging.redelivery.initial-delay=100ms",
        "gymcrm.workload.messaging.redelivery.maximum-delay=500ms",
        "management.endpoint.health.show-components=always"})
@AutoConfigureMockMvc
class WorkloadConsumerIntegrationTest {

    private static final String QUEUE = "trainer-workload.updates";
    private static final String DLQ = "DLQ.trainer-workload.updates";
    private static final Duration WAIT = Duration.ofSeconds(20);
    private static final EmbeddedTestBroker BROKER = EmbeddedTestBroker.start();

    @DynamicPropertySource
    static void broker(DynamicPropertyRegistry registry) {
        registry.add("spring.activemq.broker-url", BROKER::url);
        registry.add("spring.activemq.user", () -> EmbeddedTestBroker.USERNAME);
        registry.add("spring.activemq.password", () -> EmbeddedTestBroker.PASSWORD);
    }

    @AfterAll
    static void stopBroker() {
        BROKER.close();
    }

    @Autowired
    private ConnectionFactory connectionFactory;
    @Autowired
    private ProcessedMessageRepository processedMessages;
    @Autowired
    private JmsListenerEndpointRegistry listenerRegistry;
    @Autowired
    private MockMvc mockMvc;
    // Un espia sobre el servicio REAL: deja pasar las llamadas y permite hacerlas fallar a proposito.
    @MockitoSpyBean
    private TrainerWorkloadService service;

    private JmsTemplate sender;
    private JmsTemplate reader;
    private String trainer;

    @BeforeEach
    void setUp() {
        sender = new JmsTemplate(connectionFactory);
        reader = new JmsTemplate(connectionFactory);
        reader.setReceiveTimeout(500);
        drain(DLQ);
        trainer = "trainer." + UUID.randomUUID().toString().substring(0, 8);
    }

    private void drain(String queue) {
        while (reader.receive(queue) != null) {
            // cada test arranca con la DLQ vacia
        }
    }

    private static String body(String username, String action, int minutes, String date) {
        return "{\"trainerUsername\":\"" + username + "\",\"trainerFirstName\":\"Carlos\",\"trainerLastName\":\"Diaz\","
                + "\"isActive\":true,\"trainingDate\":\"" + date + "\",\"trainingDuration\":" + minutes
                + ",\"actionType\":\"" + action + "\"}";
    }

    /** Publica como gym-crm: texto JSON, tipo logico y grupo por trainer. */
    private void publish(String body, String type, String group, String transactionId) {
        sender.convertAndSend(QUEUE, body, message -> {
            if (type != null) {
                message.setStringProperty("_type", type);
            }
            if (group != null) {
                message.setStringProperty("JMSXGroupID", group);
            }
            if (transactionId != null) {
                message.setStringProperty("transactionId", transactionId);
            }
            return message;
        });
    }

    private void publishNotice(String username, String action, int minutes) {
        publish(body(username, action, minutes, "2026-10-16"), "workloadUpdate", username, null);
    }

    private int octoberMinutes(String username) {
        try {
            return service.getMonthlyWorkload(username, 2026, 10).trainingSummaryDuration();
        } catch (TrainerWorkloadNotFoundException unknown) {
            return -1;
        }
    }

    private TextMessage nextDeadLetter() throws Exception {
        reader.setReceiveTimeout(WAIT.toMillis());
        try {
            return (TextMessage) reader.receive(DLQ);
        } finally {
            reader.setReceiveTimeout(500);
        }
    }

    // ---- lo normal ------------------------------------------------------------------------------------------

    @Test
    @DisplayName("un aviso publicado en la cola se aplica a las horas del trainer")
    void aviso_seAplica() {
        publishNotice(trainer, "ADD", 60);
        publishNotice(trainer, "ADD", 30);

        await().atMost(WAIT).untilAsserted(() -> assertThat(octoberMinutes(trainer)).isEqualTo(90));
    }

    @Test
    @DisplayName("un DELETE publicado despues de un ADD lo resta")
    void delete_resta() {
        publishNotice(trainer, "ADD", 100);
        publishNotice(trainer, "DELETE", 40);

        await().atMost(WAIT).untilAsserted(() -> assertThat(octoberMinutes(trainer)).isEqualTo(60));
    }

    @Test
    @DisplayName("el consumidor arranca con la cantidad de consumidores configurada (escalado dentro de la instancia)")
    void arrancaConLosConsumidoresConfigurados() {
        List<Integer> consumers = new ArrayList<>();
        listenerRegistry.getListenerContainers().forEach(container ->
                consumers.add(((DefaultMessageListenerContainer) container).getConcurrentConsumers()));

        assertThat(consumers).containsExactly(3);
        listenerRegistry.getListenerContainers().forEach(container ->
                assertThat(((DefaultMessageListenerContainer) container).getMaxConcurrentConsumers())
                        .as("cantidad fija: no sube ni baja consumidores segun la carga").isEqualTo(3));
    }

    @Test
    @DisplayName("con 3 consumidores y muchos trainers, el ADD y su DELETE se procesan EN ORDEN: nadie queda con horas de mas")
    void conVariosConsumidores_seConservaElOrdenPorTrainer() {
        String prefix = "orden." + UUID.randomUUID().toString().substring(0, 6) + ".";
        int trainers = 40;
        long before = processedMessages.count();
        for (int i = 0; i < trainers; i++) {
            publishNotice(prefix + i, "ADD", 60);
            publishNotice(prefix + i, "DELETE", 60);
        }

        await().atMost(WAIT).untilAsserted(() ->
                assertThat(processedMessages.count() - before).isEqualTo(trainers * 2L));
        for (int i = 0; i < trainers; i++) {
            // 0 = se sumo y se resto. Si un DELETE se procesara antes que su ADD quedaria en 60 (o sin trainer: -1).
            assertThat(octoberMinutes(prefix + i)).as("trainer %s", prefix + i).isZero();
        }
    }

    @Test
    @DisplayName("el transactionId del mensaje se adopta en el MDC mientras se procesa (el mismo id en los logs de las dos apps)")
    void adoptaElTransactionId() {
        AtomicReference<String> seen = new AtomicReference<>();
        doAnswer(invocation -> {
            seen.set(MDC.get("transactionId"));
            return invocation.callRealMethod();
        }).when(service).updateWorkload(any(WorkloadUpdateRequest.class), anyString());

        publish(body(trainer, "ADD", 10, "2026-10-16"), "workloadUpdate", trainer, "tx-integracion-123");

        await().atMost(WAIT).untilAsserted(() -> assertThat(seen.get()).isEqualTo("tx-integracion-123"));
    }

    // ---- mensajes invalidos -> DLQ ------------------------------------------------------------------------------

    @Test
    @DisplayName("un JSON roto va a la DLQ con su cuerpo original y el motivo, sin reintentos y sin tocar las horas")
    void jsonRoto_vaALaDlq() throws Exception {
        String broken = "{\"trainerUsername\":\"" + trainer + "\", esto no es json";
        publish(broken, "workloadUpdate", trainer, "tx-roto-12345");

        TextMessage deadLetter = nextDeadLetter();

        assertThat(deadLetter).as("el mensaje invalido llego a la DLQ").isNotNull();
        assertThat(deadLetter.getText()).isEqualTo(broken);
        assertThat(deadLetter.getStringProperty("dlqReason")).startsWith("No se pudo leer el mensaje");
        assertThat(deadLetter.getStringProperty("dlqOriginalQueue")).isEqualTo(QUEUE);
        assertThat(deadLetter.getStringProperty("dlqOriginalMessageId")).startsWith("ID:");
        assertThat(deadLetter.getStringProperty("JMSXGroupID")).isEqualTo(trainer);
        assertThat(deadLetter.getStringProperty("transactionId")).isEqualTo("tx-roto-12345");
        assertThat(octoberMinutes(trainer)).as("no se creo el trainer").isEqualTo(-1);
    }

    @Test
    @DisplayName("un aviso al que le falta informacion requerida (la duracion) va a la DLQ nombrando el campo")
    void faltaInformacionRequerida_vaALaDlq() throws Exception {
        String withoutDuration = body(trainer, "ADD", 60, "2026-10-16").replace("\"trainingDuration\":60,", "");
        publish(withoutDuration, "workloadUpdate", trainer, null);

        TextMessage deadLetter = nextDeadLetter();

        assertThat(deadLetter).isNotNull();
        assertThat(deadLetter.getText()).isEqualTo(withoutDuration);
        assertThat(deadLetter.getStringProperty("dlqReason")).contains("trainingDuration");
        assertThat(octoberMinutes(trainer)).isEqualTo(-1);
    }

    @Test
    @DisplayName("un mensaje sin tipo, o de un tipo desconocido, va a la DLQ")
    void sinTipoOTipoDesconocido_vaALaDlq() throws Exception {
        publish(body(trainer, "ADD", 60, "2026-10-16"), null, trainer, null);
        publish(body(trainer, "ADD", 60, "2026-10-16"), "otroTipo", trainer, null);

        assertThat(nextDeadLetter()).isNotNull();
        assertThat(nextDeadLetter()).isNotNull();
        assertThat(octoberMinutes(trainer)).isEqualTo(-1);
    }

    @Test
    @DisplayName("un mensaje invalido no traba la cola: los avisos validos que le siguen se procesan igual")
    void mensajeInvalido_noTrabaLaCola() throws Exception {
        publish("basura", "workloadUpdate", trainer, null);
        publishNotice(trainer, "ADD", 25);

        await().atMost(WAIT).untilAsserted(() -> assertThat(octoberMinutes(trainer)).isEqualTo(25));
        assertThat(nextDeadLetter()).isNotNull();
    }

    // ---- fallas pasajeras -> reintentos -> DLQ ------------------------------------------------------------------

    @Test
    @DisplayName("una falla pasajera (la base no responde dos veces) se reintenta y el aviso termina aplicado UNA vez")
    void fallaPasajera_seReintentaYSeAplica() throws Exception {
        DataAccessResourceFailureException failure = new DataAccessResourceFailureException("la base no responde");
        doThrow(failure).doThrow(failure).doCallRealMethod()
                .when(service).updateWorkload(any(WorkloadUpdateRequest.class), anyString());

        publishNotice(trainer, "ADD", 60);

        await().atMost(WAIT).untilAsserted(() -> assertThat(octoberMinutes(trainer)).isEqualTo(60));
        reader.setReceiveTimeout(300);
        assertThat(reader.receive(DLQ)).as("no termino en la DLQ: se recupero").isNull();
    }

    @Test
    @DisplayName("si la falla no se resuelve, agotados los reintentos el broker manda el aviso a la DLQ, sin aplicarlo")
    void fallaPersistente_terminaEnLaDlq() throws Exception {
        doThrow(new DataAccessResourceFailureException("la base sigue caida"))
                .when(service).updateWorkload(any(WorkloadUpdateRequest.class), anyString());
        String notice = body(trainer, "ADD", 60, "2026-10-16");
        publish(notice, "workloadUpdate", trainer, null);

        TextMessage deadLetter = nextDeadLetter();

        assertThat(deadLetter).as("el aviso llego a la DLQ tras agotar los reintentos").isNotNull();
        assertThat(deadLetter.getText()).isEqualTo(notice);
        assertThat(deadLetter.getStringProperty("dlqDeliveryFailureCause")).contains("exceeds redelivery policy limit");
        assertThat(octoberMinutes(trainer)).isEqualTo(-1);
    }

    @Test
    @DisplayName("si el servicio se cae DESPUES de aplicar el aviso y el broker lo reentrega, las horas no se cuentan dos veces")
    void reentregaTrasAplicar_noDuplica() {
        doAnswer(invocation -> {
            invocation.callRealMethod();
            throw new IllegalStateException("se cayo despues de confirmar en la base, antes de confirmarle al broker");
        }).doCallRealMethod().when(service).updateWorkload(any(WorkloadUpdateRequest.class), anyString());

        publishNotice(trainer, "ADD", 60);

        // Primero se aplica (60); despues el broker reentrega y, durante 2 s, tiene que seguir en 60 (no pasar a 120).
        await().atMost(WAIT).untilAsserted(() -> assertThat(octoberMinutes(trainer)).isEqualTo(60));
        await().during(Duration.ofSeconds(2)).atMost(WAIT).untilAsserted(() ->
                assertThat(octoberMinutes(trainer)).isEqualTo(60));
    }

    // ---- salud --------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("el health de la app incluye al broker y esta UP")
    void health_incluyeAlBroker() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components.jms.status").value("UP"));
    }
}
