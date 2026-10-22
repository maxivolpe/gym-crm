package com.gymcrm.integration.workload;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gymcrm.service.TraineeService;
import com.gymcrm.service.TrainingService;
import com.gymcrm.support.ApiFixtures;
import com.gymcrm.support.ApiFixtures.Account;
import com.gymcrm.support.EmbeddedTestBroker;
import jakarta.jms.ConnectionFactory;
import jakarta.jms.DeliveryMode;
import jakarta.jms.JMSException;
import jakarta.jms.TextMessage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jms.UncategorizedJmsException;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.jms.core.MessagePostProcessor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doCallRealMethod;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * La integracion completa dentro de Spring: controller -> servicio -> transaccion -> JmsTemplate REAL -> un broker
 * ActiveMQ real dentro de la JVM. Verifica lo que llega a la cola y la semantica ESTRICTA: si el broker no confirma el
 * aviso, la operacion de negocio se revierte entera.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:workloadit;DB_CLOSE_DELAY=-1",
        "gymcrm.integration.workload.enabled=true",
        "gymcrm.integration.workload.send-timeout=1s"})
@AutoConfigureMockMvc
class WorkloadMessagingIntegrationTest {

    private static final String QUEUE = "trainer-workload.updates";
    private static final MediaType JSON = MediaType.APPLICATION_JSON;
    private static final ObjectMapper MAPPER = new ObjectMapper();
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
    private MockMvc mockMvc;
    @Autowired
    private TrainingService trainingService;
    @Autowired
    private TraineeService traineeService;
    @Autowired
    private ConnectionFactory connectionFactory;
    // Un espia sobre el JmsTemplate REAL: deja pasar las llamadas y permite hacer fallar una puntual.
    @MockitoSpyBean
    private JmsTemplate workloadJmsTemplate;

    private JmsTemplate reader;
    private Account trainee;
    private Account trainer;

    @BeforeEach
    void setUp() throws Exception {
        reader = new JmsTemplate(connectionFactory);
        reader.setReceiveTimeout(500);
        drain();
        String unique = UUID.randomUUID().toString().substring(0, 6);
        trainee = ApiFixtures.registerTrainee(mockMvc, "Ana", "Wk" + unique);
        trainer = ApiFixtures.registerTrainer(mockMvc, "Carlos", "Wk" + unique, "YOGA");
    }

    @AfterEach
    void restoreBroker() {
        BROKER.delaySends(Duration.ZERO);
    }

    private void drain() {
        while (reader.receive(QUEUE) != null) {
            // cada test arranca con la cola vacia
        }
    }

    private List<TextMessage> publishedMessages() throws JMSException {
        List<TextMessage> messages = new ArrayList<>();
        TextMessage message;
        while ((message = (TextMessage) reader.receive(QUEUE)) != null) {
            messages.add(message);
        }
        return messages;
    }

    private static JsonNode body(TextMessage message) throws Exception {
        return MAPPER.readTree(message.getText());
    }

    private ResultActions addTraining(int minutes) throws Exception {
        return mockMvc.perform(post("/api/trainings").header("Authorization", trainee.bearer()).contentType(JSON)
                .content("{\"traineeUsername\":\"" + trainee.username() + "\",\"trainerUsername\":\""
                        + trainer.username() + "\",\"trainingName\":\"Sesion\",\"trainingDate\":\"2026-03-01\","
                        + "\"trainingDuration\":" + minutes + "}"));
    }

    private ResultActions deleteTrainee() throws Exception {
        return mockMvc.perform(delete("/api/trainees/{username}", trainee.username())
                .header("Authorization", trainee.bearer()));
    }

    private int storedTrainings() {
        return trainingService.getTraineeTrainings(trainee.username(), null, null, null, null).size();
    }

    // ---- salud ------------------------------------------------------------------------------------------

    @Test
    @DisplayName("el health de la app incluye al broker y, con el broker arriba, esta UP")
    void health_incluyeAlBroker() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components.jms.status").value("UP"));
    }

    // ---- agregar un training ------------------------------------------------------------------------------

    @Test
    @DisplayName("agregar un training publica un ADD en la cola: JSON del contrato, persistente, agrupado por trainer y con el mismo transactionId")
    void agregarTraining_publicaAdd() throws Exception {
        String transactionId = addTraining(45).andExpect(status().isOk())
                .andReturn().getResponse().getHeader("X-Transaction-Id");

        List<TextMessage> messages = publishedMessages();
        assertThat(messages).hasSize(1);
        TextMessage message = messages.get(0);
        JsonNode body = body(message);
        assertThat(body.get("trainerUsername").asText()).isEqualTo(trainer.username());
        assertThat(body.get("trainerFirstName").asText()).isEqualTo("Carlos");
        assertThat(body.get("isActive").asBoolean()).isTrue();
        assertThat(body.get("trainingDate").asText()).isEqualTo("2026-03-01");
        assertThat(body.get("trainingDuration").asInt()).isEqualTo(45);
        assertThat(body.get("actionType").asText()).isEqualTo("ADD");
        assertThat(message.getStringProperty("_type")).isEqualTo("workloadUpdate");
        assertThat(message.getStringProperty("JMSXGroupID")).isEqualTo(trainer.username());
        assertThat(message.getJMSDeliveryMode()).isEqualTo(DeliveryMode.PERSISTENT);
        assertThat(transactionId).isNotBlank();
        assertThat(message.getStringProperty("transactionId")).isEqualTo(transactionId);
    }

    @Test
    @DisplayName("si el broker no confirma a tiempo: 504, el training NO se crea, y el aviso aparece en la cola mas tarde (por eso es ambiguo)")
    void brokerLento_504YNoSeCreaElTraining() throws Exception {
        BROKER.delaySends(Duration.ofSeconds(2));

        addTraining(45).andExpect(status().isGatewayTimeout())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.detail").value(containsString("La operacion no se realizo")));

        assertThat(storedTrainings()).isZero();
        // El broker termino guardando el aviso aunque gym-crm ya se habia rendido: un aviso "fantasma" de un training
        // que no existe. Es el costo de la semantica ambiguada, y el motivo por el que se registra como ERROR.
        reader.setReceiveTimeout(4000);
        assertThat(reader.receive(QUEUE)).as("el aviso llego igual, tarde").isNotNull();
    }

    // ---- borrar un trainee --------------------------------------------------------------------------------

    @Test
    @DisplayName("borrar un trainee publica un DELETE por cada training que se borra en cascada, todos del mismo trainer")
    void borrarTrainee_publicaUnDeletePorTraining() throws Exception {
        addTraining(30).andExpect(status().isOk());
        addTraining(45).andExpect(status().isOk());
        drain();

        deleteTrainee().andExpect(status().isOk());

        List<TextMessage> messages = publishedMessages();
        assertThat(messages).hasSize(2);
        List<Integer> durations = new ArrayList<>();
        for (TextMessage message : messages) {
            assertThat(body(message).get("actionType").asText()).isEqualTo("DELETE");
            assertThat(message.getStringProperty("JMSXGroupID")).isEqualTo(trainer.username());
            durations.add(body(message).get("trainingDuration").asInt());
        }
        assertThat(durations).containsExactlyInAnyOrder(30, 45);
    }

    @Test
    @DisplayName("borrar un trainee SIN trainings no publica nada")
    void borrarTraineeSinTrainings_noPublica() throws Exception {
        deleteTrainee().andExpect(status().isOk());

        assertThat(publishedMessages()).isEmpty();
    }

    @Test
    @DisplayName("si falla el aviso del 2do training, el trainee no se borra y el 1ro ya publicado se COMPENSA con un ADD")
    void falla2doAviso_compensaElPrimero() throws Exception {
        addTraining(30).andExpect(status().isOk());
        addTraining(45).andExpect(status().isOk());
        drain();
        // 1ra llamada: publica de verdad; 2da: falla; 3ra en adelante (la compensacion): publica de verdad.
        doCallRealMethod()
                .doThrow(new UncategorizedJmsException("el broker corto la conexion"))
                .doCallRealMethod()
                .when(workloadJmsTemplate).convertAndSend(anyString(), any(Object.class), any(MessagePostProcessor.class));

        deleteTrainee().andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value(containsString("La operacion no se realizo")));

        assertThat(storedTrainings()).as("el trainee y sus trainings siguen en su lugar").isEqualTo(2);
        List<TextMessage> messages = publishedMessages();
        assertThat(messages).hasSize(2);
        JsonNode first = body(messages.get(0));
        JsonNode compensation = body(messages.get(1));
        assertThat(first.get("actionType").asText()).isEqualTo("DELETE");
        assertThat(compensation.get("actionType").asText()).as("el aviso inverso deshace el primero").isEqualTo("ADD");
        assertThat(compensation.get("trainingDuration").asInt()).isEqualTo(first.get("trainingDuration").asInt());
        assertThat(messages.get(1).getStringProperty("JMSXGroupID"))
                .as("misma cola de orden: el ADD se procesa despues del DELETE")
                .isEqualTo(messages.get(0).getStringProperty("JMSXGroupID"));
    }

    @Test
    @DisplayName("el estado de los servicios no se contamina: tras un fallo, la siguiente operacion funciona")
    void tras_unFallo_laSiguienteOperacionFunciona() throws Exception {
        doCallRealMethod()
                .doThrow(new UncategorizedJmsException("falla puntual"))
                .doCallRealMethod()
                .when(workloadJmsTemplate).convertAndSend(anyString(), any(Object.class), any(MessagePostProcessor.class));
        // la 1ra llamada (real) publica; forzamos que la proxima falle y luego se recupere
        addTraining(10).andExpect(status().isOk());
        addTraining(20).andExpect(status().isServiceUnavailable());
        addTraining(30).andExpect(status().isOk());

        assertThat(storedTrainings()).isEqualTo(2);
        assertThat(traineeService.getTraineeByUsername(trainee.username())).isNotNull();
    }
}
