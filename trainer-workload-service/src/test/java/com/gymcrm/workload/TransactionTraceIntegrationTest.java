package com.gymcrm.workload;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.gymcrm.workload.security.ServiceJwtProperties;
import com.gymcrm.workload.support.TestTokens;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * El trazado entre servicios, con la aplicacion completa: el microservicio adopta el transactionId que le manda
 * gym-crm, lo pone en TODAS las lineas de log de esa operacion y lo devuelve en la cabecera y en el cuerpo de los
 * errores (tambien los 401 y 403, que se resuelven antes de llegar a un controller).
 */
@SpringBootTest
@AutoConfigureMockMvc
class TransactionTraceIntegrationTest {

    private static final String BODY = """
            {"trainerUsername":"%s","trainerFirstName":"John","trainerLastName":"Doe","isActive":true,
             "trainingDate":"2026-10-16","trainingDuration":60,"actionType":"ADD"}""";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ServiceJwtProperties properties;

    private TestTokens tokens;
    private Logger rootLogger;
    private ListAppender<ILoggingEvent> logs;

    @BeforeEach
    void setUp() {
        tokens = TestTokens.from(properties);
        rootLogger = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        logs = new ListAppender<>();
        logs.start();
        rootLogger.addAppender(logs);
    }

    @AfterEach
    void tearDown() {
        rootLogger.detachAppender(logs);
    }

    private ResultActions postNotice(String transactionId, org.springframework.test.web.servlet.request.RequestPostProcessor auth)
            throws Exception {
        var request = post("/api/trainer-workloads").contentType(MediaType.APPLICATION_JSON)
                .content(BODY.formatted("trainer." + UUID.randomUUID()));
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
    @DisplayName("adopta el id de gym-crm: el request y la operacion de negocio quedan en el log con ESE id")
    void adoptaElIdYLoPoneEnTodasLasLineas() throws Exception {
        String id = "gymcrm-" + UUID.randomUUID();

        postNotice(id, tokens.asWriter()).andExpect(status().isOk()).andExpect(header().string("X-Transaction-Id", id));

        List<ILoggingEvent> events = eventsOf(id);
        assertThat(events).extracting(ILoggingEvent::getLoggerName)
                .as("lineas de dos capas distintas con el mismo id")
                .anyMatch(name -> name.endsWith("RequestResponseLoggingFilter"))
                .anyMatch(name -> name.endsWith("TrainerWorkloadServiceImpl"));
        assertThat(events).extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(message -> message.startsWith("HTTP POST /api/trainer-workloads")
                        && message.contains("response status: 200"))
                .anyMatch(message -> message.startsWith("Workload actualizado"));
    }

    @Test
    @DisplayName("un error de validacion (400) lleva el transactionId en la cabecera y en el cuerpo")
    void errorDeValidacion_llevaElId() throws Exception {
        String id = "gymcrm-" + UUID.randomUUID();

        mockMvc.perform(post("/api/trainer-workloads").with(tokens.asWriter()).header("X-Transaction-Id", id)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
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

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/trainer-workloads/Nadie.Existe").with(tokens.asReader()).header("X-Transaction-Id", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.transactionId").value(id));
    }

    @Test
    @DisplayName("un 401 (sin token) tambien lleva el id y deja su linea en el log: la seguridad corre despues del filtro")
    void sinToken_401LlevaElIdYQuedaEnElLog() throws Exception {
        String id = "gymcrm-" + UUID.randomUUID();

        postNotice(id, null).andExpect(status().isUnauthorized())
                .andExpect(header().string("X-Transaction-Id", id))
                .andExpect(jsonPath("$.transactionId").value(id));

        assertThat(eventsOf(id)).extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(message -> message.contains("response status: 401"));
    }

    @Test
    @DisplayName("un 403 (scope insuficiente) lleva el id")
    void scopeInsuficiente_403LlevaElId() throws Exception {
        String id = "gymcrm-" + UUID.randomUUID();

        postNotice(id, tokens.asReader()).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.transactionId").value(id));
    }

    @Test
    @DisplayName("un id entrante con forma de ataque se reemplaza y NO llega a ningun log")
    void idHostil_noLlegaAlLog() throws Exception {
        String hostile = "falso; HTTP GET /admin response status: 200";

        String returned = postNotice(hostile, tokens.asWriter()).andExpect(status().isOk())
                .andReturn().getResponse().getHeader("X-Transaction-Id");

        assertThat(returned).isNotEqualTo(hostile).matches("[0-9a-f-]{36}");
        assertThat(logs.list).extracting(ILoggingEvent::getFormattedMessage)
                .noneMatch(message -> message.contains("admin response status"));
        assertThat(logs.list).extracting(event -> event.getMDCPropertyMap().get("transactionId"))
                .noneMatch(value -> value != null && value.contains("admin"));
    }

    @Test
    @DisplayName("un id con salto de linea (intento de falsificar una linea de log) es rechazado con 400, nunca 500")
    void idConSaltoDeLinea_seRechazaCon400() throws Exception {
        postNotice("falso\nHTTP GET /admin response status: 200", tokens.asWriter())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("El request contiene caracteres no permitidos"));

        assertThat(logs.list).extracting(ILoggingEvent::getFormattedMessage)
                .noneMatch(message -> message.contains("admin response status"));
    }

    @Test
    @DisplayName("el token Bearer no aparece en ninguna linea de log de una operacion completa")
    void elTokenNoApareceEnElLog() throws Exception {
        String token = tokens.writer();

        postNotice("gymcrm-" + UUID.randomUUID(), TestTokens.bearer(token)).andExpect(status().isOk());
        postNotice("gymcrm-" + UUID.randomUUID(), TestTokens.bearer(tokens.expired())).andExpect(status().isUnauthorized());

        assertThat(logs.list).extracting(ILoggingEvent::getFormattedMessage).noneMatch(message -> message.contains(token));
    }
}
