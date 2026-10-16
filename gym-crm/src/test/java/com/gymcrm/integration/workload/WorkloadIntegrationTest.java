package com.gymcrm.integration.workload;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gymcrm.integration.workload.FakeWorkloadServer.Behavior;
import com.gymcrm.integration.workload.FakeWorkloadServer.RecordedRequest;
import com.gymcrm.service.TraineeService;
import com.gymcrm.service.TrainingService;
import com.gymcrm.support.ApiFixtures;
import com.gymcrm.support.ApiFixtures.Account;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * La integracion completa dentro de Spring: controller -> servicio -> transaccion -> cliente HTTP REAL ->
 * load balancer -> un trainer-workload-service falso. El load balancer resuelve el nombre del servicio con una
 * instancia estatica (el "discovery" simple de Spring Cloud), asi que se recorre el MISMO camino que en
 * produccion, solo que Eureka se reemplaza por una direccion fija. Verifica la semantica ESTRICTA: si el aviso
 * no se confirma, la operacion de negocio se revierte entera.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:workloadit;DB_CLOSE_DELAY=-1",
        "gymcrm.integration.workload.enabled=true",
        "gymcrm.integration.workload.connect-timeout=500ms",
        "gymcrm.integration.workload.read-timeout=700ms"})
@AutoConfigureMockMvc
class WorkloadIntegrationTest {

    private static final MediaType JSON = MediaType.APPLICATION_JSON;
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final FakeWorkloadServer SERVER = FakeWorkloadServer.start();

    @DynamicPropertySource
    static void workloadInstance(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.discovery.client.simple.instances.trainer-workload-service[0].uri", SERVER::url);
    }

    @AfterAll
    static void stopServer() {
        SERVER.close();
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private CircuitBreaker circuitBreaker;
    @Autowired
    private TrainingService trainingService;
    @Autowired
    private TraineeService traineeService;
    @Autowired
    private MeterRegistry meterRegistry;
    @Value("${gymcrm.integration.workload.jwt.secret}")
    private String serviceSecret;

    private Account trainee;
    private Account trainer;

    @BeforeEach
    void setUp() throws Exception {
        SERVER.reset();
        circuitBreaker.reset();
        String unique = UUID.randomUUID().toString().substring(0, 6);
        trainee = ApiFixtures.registerTrainee(mockMvc, "Ana", "Wk" + unique);
        trainer = ApiFixtures.registerTrainer(mockMvc, "Carlos", "Wk" + unique, "YOGA");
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

    private static JsonNode json(RecordedRequest request) throws Exception {
        return MAPPER.readTree(request.body());
    }

    // ---- agregar un training ------------------------------------------------------------------------

    @Test
    @DisplayName("agregar un training avisa al microservicio: ADD, con token de servicio valido y el mismo transactionId")
    void agregarTraining_avisaConAddTokenYTransactionId() throws Exception {
        String transactionId = addTraining(45).andExpect(status().isOk())
                .andReturn().getResponse().getHeader("X-Transaction-Id");

        assertThat(SERVER.requests()).hasSize(1);
        RecordedRequest request = SERVER.requests().get(0);
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.path()).isEqualTo("/api/trainer-workloads");
        JsonNode body = json(request);
        assertThat(body.get("trainerUsername").asText()).isEqualTo(trainer.username());
        assertThat(body.get("trainerFirstName").asText()).isEqualTo("Carlos");
        assertThat(body.get("isActive").asBoolean()).isTrue();
        assertThat(body.get("trainingDate").asText()).isEqualTo("2026-03-01");
        assertThat(body.get("trainingDuration").asInt()).isEqualTo(45);
        assertThat(body.get("actionType").asText()).isEqualTo("ADD");

        Claims token = Jwts.parser().verifyWith(Keys.hmacShaKeyFor(serviceSecret.getBytes(StandardCharsets.UTF_8)))
                .build().parseSignedClaims(request.header("authorization").substring("Bearer ".length())).getPayload();
        assertThat(token.getIssuer()).isEqualTo("gym-crm");
        assertThat(token.getAudience()).containsExactly("trainer-workload-service");
        assertThat(token.get("scope", String.class)).isEqualTo("workload:write");

        assertThat(request.header("x-transaction-id"))
                .as("el id de la transaccion viaja al microservicio").isNotBlank().isEqualTo(transactionId);
        assertThat(storedTrainings()).isEqualTo(1);
    }

    @Test
    @DisplayName("si el microservicio esta caido (503) el training NO se crea y la API responde 503")
    void agregarTraining_microservicioCaido_503YSeRevierte() throws Exception {
        SERVER.respondWith(503);

        addTraining(45).andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.detail").value(containsString("La operacion no se realizo")))
                .andExpect(jsonPath("$.transactionId").exists());

        assertThat(storedTrainings()).as("la transaccion se revirtio: no quedo el training").isZero();
        assertThat(SERVER.requests()).hasSize(1);
    }

    @Test
    @DisplayName("si el microservicio no responde a tiempo, 504 y el training NO se crea")
    void agregarTraining_timeout_504YSeRevierte() throws Exception {
        SERVER.enqueue(Behavior.slow(Duration.ofSeconds(3)));

        addTraining(45).andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.detail").value(containsString("no respondio a tiempo")));

        assertThat(storedTrainings()).isZero();
    }

    @Test
    @DisplayName("si el microservicio rechaza el aviso (401), 502 y el training NO se crea")
    void agregarTraining_avisoRechazado_502YSeRevierte() throws Exception {
        SERVER.respondWith(401);

        addTraining(45).andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.detail").value(containsString("HTTP 401")));

        assertThat(storedTrainings()).isZero();
    }

    // ---- borrar un trainee ----------------------------------------------------------------------------

    @Test
    @DisplayName("borrar un trainee avisa un DELETE por cada training que se borra en cascada")
    void borrarTrainee_avisaUnDeletePorTraining() throws Exception {
        addTraining(45).andExpect(status().isOk());
        addTraining(30).andExpect(status().isOk());
        SERVER.reset();

        deleteTrainee().andExpect(status().isOk());

        List<RecordedRequest> requests = SERVER.requests();
        assertThat(requests).hasSize(2);
        assertThat(requests).allSatisfy(request -> {
            JsonNode body = json(request);
            assertThat(body.get("actionType").asText()).isEqualTo("DELETE");
            assertThat(body.get("trainerUsername").asText()).isEqualTo(trainer.username());
        });
        assertThat(requests.stream().map(request -> {
            try {
                return json(request).get("trainingDuration").asInt();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        })).containsExactlyInAnyOrder(45, 30);
        assertThat(traineeService.getTraineeByUsername(trainee.username())).isEmpty();
    }

    @Test
    @DisplayName("borrar un trainee SIN trainings no llama al microservicio")
    void borrarTraineeSinTrainings_noLlamaAlMicroservicio() throws Exception {
        deleteTrainee().andExpect(status().isOk());

        assertThat(SERVER.requests()).isEmpty();
    }

    @Test
    @DisplayName("si el microservicio esta caido el trainee NO se borra: 503 y todo sigue en su lugar")
    void borrarTrainee_microservicioCaido_503YSeRevierte() throws Exception {
        addTraining(45).andExpect(status().isOk());
        SERVER.respondWith(503);

        deleteTrainee().andExpect(status().isServiceUnavailable());

        assertThat(traineeService.getTraineeByUsername(trainee.username())).isPresent();
        assertThat(storedTrainings()).isEqualTo(1);
    }

    @Test
    @DisplayName("si falla el aviso del 2do training, el trainee no se borra y el 1ro ya avisado se COMPENSA con un ADD")
    void borrarTrainee_falloParcial_revierteYCompensa() throws Exception {
        addTraining(45).andExpect(status().isOk());
        addTraining(30).andExpect(status().isOk());
        SERVER.reset();
        // 1er DELETE: bien. 2do DELETE: el microservicio revienta. Luego (por defecto) acepta la compensacion.
        SERVER.enqueue(Behavior.status(200), Behavior.status(500));

        deleteTrainee().andExpect(status().isBadGateway());

        assertThat(traineeService.getTraineeByUsername(trainee.username())).as("el trainee sigue existiendo").isPresent();
        assertThat(storedTrainings()).as("y sus 2 trainings tambien").isEqualTo(2);

        List<RecordedRequest> requests = SERVER.requests();
        assertThat(requests).hasSize(3);
        JsonNode first = json(requests.get(0));
        JsonNode second = json(requests.get(1));
        JsonNode compensation = json(requests.get(2));
        assertThat(first.get("actionType").asText()).isEqualTo("DELETE");
        assertThat(second.get("actionType").asText()).isEqualTo("DELETE");
        assertThat(compensation.get("actionType").asText()).as("se deshace el aviso que SI se entrego").isEqualTo("ADD");
        assertThat(compensation.get("trainingDuration").asInt()).isEqualTo(first.get("trainingDuration").asInt());
    }

    // ---- circuit breaker ------------------------------------------------------------------------------

    @Test
    @DisplayName("tras 5 fallas el circuito se abre: el siguiente request responde 503 SIN llamar al microservicio, y se recupera")
    void circuitBreaker_seAbreRechazaSinLlamarYSeRecupera() throws Exception {
        SERVER.respondWith(503);
        for (int i = 0; i < 5; i++) {
            addTraining(45).andExpect(status().isServiceUnavailable());
        }
        assertThat(circuitBreaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);
        assertThat(SERVER.requests()).hasSize(5);

        addTraining(45).andExpect(status().isServiceUnavailable());
        assertThat(SERVER.requests()).as("con el circuito abierto no se llama al servicio").hasSize(5);

        SERVER.respondWith(200);
        circuitBreaker.transitionToHalfOpenState();   // en vez de esperar los 10 s de la espera configurada
        for (int i = 0; i < 3; i++) {
            addTraining(45).andExpect(status().isOk());
        }
        assertThat(circuitBreaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
        assertThat(storedTrainings()).isEqualTo(3);
    }

    @Test
    @DisplayName("el estado del circuit breaker se publica como metrica de Micrometer (Prometheus)")
    void circuitBreaker_publicaMetricas() {
        assertThat(meterRegistry.find("resilience4j.circuitbreaker.state")
                .tag("name", WorkloadClientConfig.CIRCUIT_BREAKER_NAME).gauges()).isNotEmpty();
    }
}
