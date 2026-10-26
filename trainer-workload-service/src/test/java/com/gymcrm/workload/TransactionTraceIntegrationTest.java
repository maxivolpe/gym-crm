package com.gymcrm.workload;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.gymcrm.workload.domain.ActionType;
import com.gymcrm.workload.dto.WorkloadUpdateRequest;
import com.gymcrm.workload.security.ServiceJwtProperties;
import com.gymcrm.workload.service.TrainerTrainingSummaryService;
import com.gymcrm.workload.support.TestTokens;
import com.gymcrm.workload.support.WithEmbeddedMongo;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * El trazado de los requests HTTP, con la aplicacion completa: el microservicio adopta el transactionId que trae el
 * request, lo pone en las lineas de log de esa operacion y lo devuelve en la cabecera y en el cuerpo de los errores
 * (tambien los 401 y 403, que se resuelven antes de llegar a un controller). El trazado de los AVISOS que llegan por la
 * cola (el id viaja como propiedad del mensaje) lo prueba WorkloadConsumerIntegrationTest.
 */
@WithEmbeddedMongo
@SpringBootTest
@AutoConfigureMockMvc
class TransactionTraceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ServiceJwtProperties properties;
    @Autowired
    private TrainerTrainingSummaryService service;

    private TestTokens tokens;
    private String username;
    private Logger rootLogger;
    private ListAppender<ILoggingEvent> logs;

    @BeforeEach
    void setUp() {
        tokens = TestTokens.from(properties);
        username = "trainer." + UUID.randomUUID();
        service.updateWorkload(new WorkloadUpdateRequest(username, "John", "Doe", true, LocalDate.of(2026, 10, 16), 60,
                ActionType.ADD), "ID:test-" + UUID.randomUUID());
        rootLogger = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        logs = new ListAppender<>();
        logs.start();
        rootLogger.addAppender(logs);
    }

    @AfterEach
    void tearDown() {
        rootLogger.detachAppender(logs);
    }

    /** Consulta el resumen del trainer que existe, con el id de transaccion y la credencial indicados (puede ser null). */
    private ResultActions summary(String transactionId, RequestPostProcessor auth) throws Exception {
        var request = get("/api/trainer-workloads/{username}", username);
        if (transactionId != null) {
            request.header("X-Transaction-Id", transactionId);
        }
        return mockMvc.perform(auth == null ? request : request.with(auth));
    }

    private List<ILoggingEvent> eventsOf(String transactionId) {
        return logs.list.stream()
                .filter(event -> transactionId.equals(event.getMDCPropertyMap().get("transactionId")))
                .toList();
    }

    @Test
    @DisplayName("adopta el id que trae el request: la respuesta lo devuelve y la linea de log del request lo lleva")
    void adoptaElId() throws Exception {
        String id = "gymcrm-" + UUID.randomUUID();

        summary(id, tokens.asReader()).andExpect(status().isOk()).andExpect(header().string("X-Transaction-Id", id));

        assertThat(eventsOf(id)).extracting(ILoggingEvent::getLoggerName)
                .anyMatch(name -> name.endsWith("RequestResponseLoggingFilter"));
        assertThat(eventsOf(id)).extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(message -> message.startsWith("HTTP GET /api/trainer-workloads/" + username)
                        && message.contains("response status: 200"));
    }

    @Test
    @DisplayName("sin id en el request genera uno propio y lo devuelve")
    void sinId_segeneraUno() throws Exception {
        String returned = summary(null, tokens.asReader()).andExpect(status().isOk())
                .andReturn().getResponse().getHeader("X-Transaction-Id");

        assertThat(returned).matches("[0-9a-f-]{36}");
    }

    @Test
    @DisplayName("un error de validacion (400) lleva el transactionId en la cabecera y en el cuerpo")
    void errorDeValidacion_llevaElId() throws Exception {
        String id = "gymcrm-" + UUID.randomUUID();

        mockMvc.perform(get("/api/trainer-workloads/{username}/years/2026/months/13", username)
                        .with(tokens.asReader()).header("X-Transaction-Id", id))
                .andExpect(status().isBadRequest())
                .andExpect(header().string("X-Transaction-Id", id))
                .andExpect(jsonPath("$.transactionId").value(id));

        assertThat(eventsOf(id)).extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(message -> message.contains("response status: 400"));
    }

    @Test
    @DisplayName("un 404 de negocio lleva el transactionId")
    void noEncontrado_llevaElId() throws Exception {
        String id = "gymcrm-" + UUID.randomUUID();

        mockMvc.perform(get("/api/trainer-workloads/Nadie.Existe").with(tokens.asReader())
                        .header("X-Transaction-Id", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.transactionId").value(id));
    }

    @Test
    @DisplayName("un 401 (sin token) tambien lleva el id y deja su linea en el log: la seguridad corre despues del filtro")
    void sinToken_401LlevaElIdYQuedaEnElLog() throws Exception {
        String id = "gymcrm-" + UUID.randomUUID();

        summary(id, null).andExpect(status().isUnauthorized())
                .andExpect(header().string("X-Transaction-Id", id))
                .andExpect(jsonPath("$.transactionId").value(id));

        assertThat(eventsOf(id)).extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(message -> message.contains("response status: 401"));
    }

    @Test
    @DisplayName("un 403 (token valido pero sin el scope de consulta) lleva el id")
    void scopeInsuficiente_403LlevaElId() throws Exception {
        String id = "gymcrm-" + UUID.randomUUID();

        summary(id, TestTokens.bearer(tokens.valid("otro:scope"))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.transactionId").value(id));
    }

    @Test
    @DisplayName("un id entrante con forma de ataque se reemplaza y NO llega a ningun log")
    void idHostil_noLlegaAlLog() throws Exception {
        String hostile = "falso; HTTP GET /admin response status: 200";

        String returned = summary(hostile, tokens.asReader()).andExpect(status().isOk())
                .andReturn().getResponse().getHeader("X-Transaction-Id");

        assertThat(returned).isNotEqualTo(hostile).matches("[0-9a-f-]{36}");
        assertThat(logs.list).extracting(ILoggingEvent::getFormattedMessage)
                .noneMatch(message -> message.contains("admin response status"));
        assertThat(logs.list).extracting(event -> event.getMDCPropertyMap().get("transactionId"))
                .noneMatch(value -> value != null && value.contains("admin"));
    }

    @Test
    @DisplayName("un id con salto de linea (intento de falsificar una linea de log) se descarta: el request sigue y no llega al log")
    void idConSaltoDeLinea_seDescarta() throws Exception {
        String returned = summary("falso\nHTTP GET /admin response status: 200", tokens.asReader())
                .andExpect(status().isOk()).andReturn().getResponse().getHeader("X-Transaction-Id");

        assertThat(returned).matches("[0-9a-f-]{36}");
        assertThat(logs.list).extracting(ILoggingEvent::getFormattedMessage)
                .noneMatch(message -> message.contains("admin response status"));
    }

    @Test
    @DisplayName("el token Bearer no aparece en ninguna linea de log de una consulta completa")
    void elTokenNoApareceEnElLog() throws Exception {
        String token = tokens.reader();

        summary("gymcrm-" + UUID.randomUUID(), TestTokens.bearer(token)).andExpect(status().isOk());
        summary("gymcrm-" + UUID.randomUUID(), TestTokens.bearer(tokens.expired())).andExpect(status().isUnauthorized());

        assertThat(logs.list).extracting(ILoggingEvent::getFormattedMessage).noneMatch(message -> message.contains(token));
    }
}
