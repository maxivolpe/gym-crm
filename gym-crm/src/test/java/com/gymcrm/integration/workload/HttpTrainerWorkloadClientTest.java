package com.gymcrm.integration.workload;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gymcrm.integration.workload.FakeWorkloadServer.Behavior;
import com.gymcrm.integration.workload.FakeWorkloadServer.RecordedRequest;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * El cliente contra un servidor HTTP de verdad (el falso): que manda lo que tiene que mandar, que traduce cada
 * falla a la excepcion correcta y que el circuit breaker abre, rechaza sin llamar y se recupera.
 */
class HttpTrainerWorkloadClientTest {

    private static final String SECRET = "unit-test-secret-0123456789-abcdefghijklmnop";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final WorkloadNotice NOTICE = new WorkloadNotice("Carlos.Diaz", "Carlos", "Diaz", true,
            LocalDate.of(2026, 10, 16), 60, WorkloadAction.ADD);

    private FakeWorkloadServer server;
    private ServiceTokenIssuer tokenIssuer;

    @BeforeEach
    void setUp() {
        server = FakeWorkloadServer.start();
        tokenIssuer = new ServiceTokenIssuer(new ServiceJwtProperties(SECRET, "gym-crm", "trainer-workload-service",
                Duration.ofMinutes(2)), Clock.systemUTC());
    }

    @AfterEach
    void tearDown() {
        server.close();
        MDC.clear();
    }

    private static WorkloadClientProperties properties(String url, Duration readTimeout, int windowAndMinimum,
                                                       Duration openWait) {
        return new WorkloadClientProperties(url, Duration.ofMillis(500), readTimeout,
                new WorkloadClientProperties.CircuitBreakerSettings(windowAndMinimum, windowAndMinimum, 50f, openWait, 2));
    }

    private CircuitBreaker breakerFor(WorkloadClientProperties properties) {
        return new WorkloadClientConfig().workloadCircuitBreakerRegistry(properties)
                .circuitBreaker(WorkloadClientConfig.CIRCUIT_BREAKER_NAME);
    }

    private HttpTrainerWorkloadClient clientFor(String url, CircuitBreaker breaker, WorkloadClientProperties properties) {
        RestClient restClient = RestClient.builder().baseUrl(url)
                .requestFactory(WorkloadClientConfig.requestFactory(properties)).build();
        return new HttpTrainerWorkloadClient(restClient, breaker, tokenIssuer);
    }

    /** Cliente con valores comodos: timeout de lectura corto y un circuito que NO se abre en estas pruebas. */
    private HttpTrainerWorkloadClient client() {
        WorkloadClientProperties properties = properties(server.url(), Duration.ofMillis(400), 100, Duration.ofSeconds(30));
        return clientFor(server.url(), breakerFor(properties), properties);
    }

    // ---- lo que se envia ----------------------------------------------------------------------------

    @Test
    @DisplayName("manda un POST a /api/trainer-workloads con el JSON del contrato")
    void send_mandaElContratoJson() throws Exception {
        client().send(NOTICE);

        RecordedRequest request = server.requests().get(0);
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.path()).isEqualTo("/api/trainer-workloads");
        assertThat(request.header("content-type")).startsWith("application/json");
        JsonNode body = JSON.readTree(request.body());
        assertThat(body.fieldNames()).toIterable().containsExactlyInAnyOrder("trainerUsername", "trainerFirstName",
                "trainerLastName", "isActive", "trainingDate", "trainingDuration", "actionType");
        assertThat(body.get("trainerUsername").asText()).isEqualTo("Carlos.Diaz");
        assertThat(body.get("trainerFirstName").asText()).isEqualTo("Carlos");
        assertThat(body.get("trainerLastName").asText()).isEqualTo("Diaz");
        assertThat(body.get("isActive").asBoolean()).isTrue();
        assertThat(body.get("trainingDate").asText()).isEqualTo("2026-10-16");
        assertThat(body.get("trainingDuration").asInt()).isEqualTo(60);
        assertThat(body.get("actionType").asText()).isEqualTo("ADD");
    }

    @Test
    @DisplayName("un aviso de borrado viaja con actionType DELETE")
    void send_delete() throws Exception {
        client().send(new WorkloadNotice("Carlos.Diaz", "Carlos", "Diaz", false, LocalDate.of(2026, 1, 5), 30,
                WorkloadAction.DELETE));

        JsonNode body = JSON.readTree(server.requests().get(0).body());
        assertThat(body.get("actionType").asText()).isEqualTo("DELETE");
        assertThat(body.get("isActive").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("lleva un token Bearer de servicio valido: emisor, destinatario, scope de escritura y vigencia")
    void send_llevaUnTokenBearerValido() {
        client().send(NOTICE);

        String authorization = server.requests().get(0).header("authorization");
        assertThat(authorization).startsWith("Bearer ");
        Claims claims = Jwts.parser().verifyWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).build()
                .parseSignedClaims(authorization.substring("Bearer ".length())).getPayload();
        assertThat(claims.getIssuer()).isEqualTo("gym-crm");
        assertThat(claims.getAudience()).containsExactly("trainer-workload-service");
        assertThat(claims.get("scope", String.class)).isEqualTo("workload:write");
    }

    @Test
    @DisplayName("cada llamada lleva un token nuevo")
    void send_unTokenPorLlamada() {
        HttpTrainerWorkloadClient client = client();

        client.send(NOTICE);
        client.send(NOTICE);

        List<RecordedRequest> requests = server.requests();
        assertThat(requests.get(0).header("authorization")).isNotEqualTo(requests.get(1).header("authorization"));
    }

    @Test
    @DisplayName("propaga el transactionId del request actual en la cabecera X-Transaction-Id")
    void send_propagaElTransactionId() {
        MDC.put("transactionId", "tx-123");

        client().send(NOTICE);

        assertThat(server.requests().get(0).header("x-transaction-id")).isEqualTo("tx-123");
    }

    @Test
    @DisplayName("sin transactionId en el contexto no manda la cabecera")
    void send_sinTransactionId_noMandaLaCabecera() {
        client().send(NOTICE);

        assertThat(server.requests().get(0).header("x-transaction-id")).isNull();
    }

    // ---- como traduce las fallas --------------------------------------------------------------------

    @Test
    @DisplayName("un 503 del servicio es 'no disponible': el aviso no se aplico")
    void send_503_noDisponible() {
        server.respondWith(503);

        assertThatThrownBy(() -> client().send(NOTICE)).isInstanceOf(WorkloadUnavailableException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 401, 403, 404, 409, 500, 502})
    @DisplayName("cualquier otro error HTTP es 'rechazado' y conserva el codigo")
    void send_otroErrorHttp_rechazado(int status) {
        server.respondWith(status);

        assertThatThrownBy(() -> client().send(NOTICE))
                .isInstanceOfSatisfying(WorkloadRejectedException.class,
                        rejected -> assertThat(rejected.remoteStatus()).isEqualTo(status));
    }

    @Test
    @DisplayName("si no se puede ni conectar (servidor caido) es 'no disponible'")
    void send_conexionRechazada_noDisponible() {
        HttpTrainerWorkloadClient client = client();
        server.close();

        assertThatThrownBy(() -> client.send(NOTICE)).isInstanceOf(WorkloadUnavailableException.class);
    }

    @Test
    @DisplayName("si el servicio tarda mas que el timeout de lectura es 'timeout': resultado desconocido")
    void send_respuestaLenta_timeout() {
        server.enqueue(Behavior.slow(Duration.ofSeconds(2)));

        assertThatThrownBy(() -> client().send(NOTICE)).isInstanceOf(WorkloadTimeoutException.class);
    }

    @Test
    @DisplayName("si el servicio corta la conexion tras recibir el aviso, el resultado tambien es desconocido")
    void send_conexionCortada_timeout() {
        server.enqueue(Behavior.drop());

        assertThatThrownBy(() -> client().send(NOTICE)).isInstanceOf(WorkloadTimeoutException.class);
    }

    // ---- circuit breaker -----------------------------------------------------------------------------

    @Test
    @DisplayName("tras varias fallas el circuito se abre y rechaza SIN llamar al servicio")
    void circuito_seAbreYRechazaSinLlamar() {
        WorkloadClientProperties properties = properties(server.url(), Duration.ofMillis(400), 3, Duration.ofSeconds(30));
        CircuitBreaker breaker = breakerFor(properties);
        HttpTrainerWorkloadClient client = clientFor(server.url(), breaker, properties);
        server.respondWith(503);

        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> client.send(NOTICE)).isInstanceOf(WorkloadUnavailableException.class);
        }
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);
        int callsBeforeRejection = server.requests().size();

        assertThatThrownBy(() -> client.send(NOTICE))
                .isInstanceOf(WorkloadUnavailableException.class)
                .hasMessageContaining("abierto");
        assertThat(server.requests()).as("con el circuito abierto no se llama al servicio").hasSize(callsBeforeRejection);
    }

    @Test
    @DisplayName("los timeouts tambien cuentan como falla y abren el circuito")
    void circuito_losTimeoutsCuentanComoFalla() {
        WorkloadClientProperties properties = properties(server.url(), Duration.ofMillis(200), 2, Duration.ofSeconds(30));
        CircuitBreaker breaker = breakerFor(properties);
        HttpTrainerWorkloadClient client = clientFor(server.url(), breaker, properties);
        server.enqueue(Behavior.slow(Duration.ofSeconds(1)), Behavior.slow(Duration.ofSeconds(1)));

        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(() -> client.send(NOTICE)).isInstanceOf(WorkloadTimeoutException.class);
        }

        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);
    }

    @Test
    @DisplayName("pasada la espera prueba de nuevo y, si el servicio volvio, se cierra")
    void circuito_seRecuperaCuandoElServicioVuelve() throws Exception {
        WorkloadClientProperties properties = properties(server.url(), Duration.ofMillis(400), 3, Duration.ofMillis(300));
        CircuitBreaker breaker = breakerFor(properties);
        HttpTrainerWorkloadClient client = clientFor(server.url(), breaker, properties);
        server.respondWith(503);
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> client.send(NOTICE)).isInstanceOf(WorkloadUnavailableException.class);
        }
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);

        server.respondWith(200);      // el servicio "se recupero"
        Thread.sleep(500);            // mas que waitDurationInOpenState: pasa solo a HALF_OPEN
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.HALF_OPEN);
        client.send(NOTICE);
        client.send(NOTICE);          // las 2 llamadas de prueba permitidas salen bien

        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    @DisplayName("si las llamadas de prueba vuelven a fallar, el circuito se reabre")
    void circuito_seReabreSiLaPruebaFalla() throws Exception {
        WorkloadClientProperties properties = properties(server.url(), Duration.ofMillis(400), 3, Duration.ofMillis(300));
        CircuitBreaker breaker = breakerFor(properties);
        HttpTrainerWorkloadClient client = clientFor(server.url(), breaker, properties);
        server.respondWith(503);
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> client.send(NOTICE)).isInstanceOf(WorkloadUnavailableException.class);
        }

        Thread.sleep(500);
        assertThatThrownBy(() -> client.send(NOTICE)).isInstanceOf(WorkloadUnavailableException.class);
        assertThatThrownBy(() -> client.send(NOTICE)).isInstanceOf(WorkloadUnavailableException.class);

        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);
    }

    @Test
    @DisplayName("un 4xx NO abre el circuito: el servicio esta vivo, el problema es del aviso o del token")
    void circuito_unCuatroXXNoCuentaComoFalla() {
        WorkloadClientProperties properties = properties(server.url(), Duration.ofMillis(400), 3, Duration.ofSeconds(30));
        CircuitBreaker breaker = breakerFor(properties);
        HttpTrainerWorkloadClient client = clientFor(server.url(), breaker, properties);
        server.respondWith(401);

        for (int i = 0; i < 6; i++) {
            assertThatThrownBy(() -> client.send(NOTICE)).isInstanceOf(WorkloadRejectedException.class);
        }

        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
        assertThat(server.requests()).hasSize(6);
    }

    @Test
    @DisplayName("un 5xx distinto de 503 si cuenta como falla")
    void circuito_unCincoXXCuentaComoFalla() {
        WorkloadClientProperties properties = properties(server.url(), Duration.ofMillis(400), 3, Duration.ofSeconds(30));
        CircuitBreaker breaker = breakerFor(properties);
        HttpTrainerWorkloadClient client = clientFor(server.url(), breaker, properties);
        server.respondWith(500);

        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> client.send(NOTICE)).isInstanceOf(WorkloadRejectedException.class);
        }

        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);
    }

    // ---- el load balancer ---------------------------------------------------------------------------

    private HttpTrainerWorkloadClient clientWhoseTransportFails(RuntimeException failure) {
        WorkloadClientProperties properties = properties(server.url(), Duration.ofMillis(400), 100, Duration.ofSeconds(30));
        RestClient restClient = RestClient.builder().baseUrl(server.url())
                .requestInterceptor((request, body, execution) -> {
                    throw failure;
                }).build();
        return new HttpTrainerWorkloadClient(restClient, breakerFor(properties), tokenIssuer);
    }

    @Test
    @DisplayName("si Eureka no tiene ninguna instancia registrada (el load balancer lo avisa) es 'no disponible'")
    void send_sinInstanciasRegistradas_noDisponible() {
        HttpTrainerWorkloadClient client = clientWhoseTransportFails(
                new IllegalStateException("No instances available for trainer-workload-service"));

        assertThatThrownBy(() -> client.send(NOTICE))
                .isInstanceOf(WorkloadUnavailableException.class)
                .hasMessageContaining("ninguna instancia");
    }

    @Test
    @DisplayName("un IllegalStateException que NO es del load balancer no se disfraza de 'no disponible'")
    void send_otroIllegalState_seRelanza() {
        IllegalStateException bug = new IllegalStateException("otra cosa distinta");
        HttpTrainerWorkloadClient client = clientWhoseTransportFails(bug);

        assertThatThrownBy(() -> client.send(NOTICE)).isSameAs(bug);
    }

    @Test
    @DisplayName("countsAsFailure: solo no disponible, timeout y 5xx cuentan")
    void countsAsFailure_clasificaCadaExcepcion() {
        assertThat(WorkloadClientConfig.countsAsFailure(new WorkloadUnavailableException("x", null))).isTrue();
        assertThat(WorkloadClientConfig.countsAsFailure(new WorkloadTimeoutException("x", null))).isTrue();
        assertThat(WorkloadClientConfig.countsAsFailure(new WorkloadRejectedException(500, "x", null))).isTrue();
        assertThat(WorkloadClientConfig.countsAsFailure(new WorkloadRejectedException(400, "x", null))).isFalse();
        assertThat(WorkloadClientConfig.countsAsFailure(new IllegalStateException("otro"))).isFalse();
    }
}
