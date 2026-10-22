package com.gymcrm.workload;

import com.gymcrm.workload.domain.ActionType;
import com.gymcrm.workload.dto.WorkloadUpdateRequest;
import com.gymcrm.workload.security.ServiceJwtProperties;
import com.gymcrm.workload.service.TrainerWorkloadService;
import com.gymcrm.workload.support.TestTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * La aplicacion completa (controller + servicio + base H2 + Swagger) atacada por HTTP. Los avisos entran como lo hacen
 * en produccion, por el servicio (que es lo que llama el consumidor de la cola, ver WorkloadConsumerIntegrationTest), y
 * la API HTTP es de solo lectura. Cubre el flujo de punta a punta y el contrato OpenAPI que se publica.
 */
@SpringBootTest
@AutoConfigureMockMvc
class TrainerWorkloadApiIntegrationTest {

    private static final String SUMMARY = "/api/trainer-workloads/{username}";
    private static final String MONTH = "/api/trainer-workloads/{username}/years/{year}/months/{month}";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ServiceJwtProperties properties;

    @Autowired
    private TrainerWorkloadService service;

    private TestTokens tokens;

    private String username;

    @BeforeEach
    void setUp() {
        username = "trainer." + UUID.randomUUID();
        tokens = TestTokens.from(properties);
    }

    /** Un aviso como el que llega por la cola: el mismo servicio, con un id de mensaje propio. */
    private void notice(String date, int minutes, ActionType action) {
        service.updateWorkload(new WorkloadUpdateRequest(username, "John", "Doe", true, LocalDate.parse(date), minutes,
                action), "ID:test-" + UUID.randomUUID());
    }

    @Test
    @DisplayName("flujo completo: ADD, ADD, ADD, DELETE parcial y consulta del resumen y de un mes")
    void flujoCompleto() throws Exception {
        notice("2026-10-16", 60, ActionType.ADD);
        notice("2026-10-30", 45, ActionType.ADD);
        notice("2026-11-02", 30, ActionType.ADD);
        notice("2026-10-20", 15, ActionType.DELETE);

        mockMvc.perform(get(SUMMARY, username).with(tokens.asReader()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainerUsername").value(username))
                .andExpect(jsonPath("$.trainerFirstName").value("John"))
                .andExpect(jsonPath("$.trainerStatus").value(true))
                .andExpect(jsonPath("$.years.length()").value(1))
                .andExpect(jsonPath("$.years[0].year").value(2026))
                .andExpect(jsonPath("$.years[0].months[0].month").value(10))
                .andExpect(jsonPath("$.years[0].months[0].trainingSummaryDuration").value(90))
                .andExpect(jsonPath("$.years[0].months[1].month").value(11))
                .andExpect(jsonPath("$.years[0].months[1].trainingSummaryDuration").value(30));

        mockMvc.perform(get(MONTH, username, 2026, 10).with(tokens.asReader()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainingSummaryDuration").value(90));
        mockMvc.perform(get(MONTH, username, 2026, 12).with(tokens.asReader()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainingSummaryDuration").value(0));
    }

    @Test
    @DisplayName("un trainer que nunca recibio avisos responde 404, no 500")
    void trainerDesconocido_responde404() throws Exception {
        mockMvc.perform(get(SUMMARY, username).with(tokens.asReader()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(MONTH, username, 2026, 10).with(tokens.asReader()))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("la API ya no recibe avisos por HTTP: un POST con un aviso valido no registra nada")
    void postDeAvisos_yaNoExiste() throws Exception {
        String body = """
                {"trainerUsername":"%s","trainerFirstName":"John","trainerLastName":"Doe","isActive":true,
                 "trainingDate":"2026-10-16","trainingDuration":60,"actionType":"ADD"}""".formatted(username);

        mockMvc.perform(post("/api/trainer-workloads").with(tokens.asReader()).contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().is4xxClientError());

        mockMvc.perform(get(SUMMARY, username).with(tokens.asReader())).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("el contrato OpenAPI publica solo las 2 consultas, con su esquema y la seguridad Bearer")
    void contratoOpenApi_publicaLasConsultas() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/trainer-workloads']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/trainer-workloads/{username}'].get.summary")
                        .value("Get trainer workload"))
                .andExpect(jsonPath("$.paths['/api/trainer-workloads/{username}'].get.responses['404']").exists())
                .andExpect(jsonPath("$.paths['/api/trainer-workloads/{username}/years/{year}/months/{month}'].get")
                        .exists())
                .andExpect(jsonPath("$.components.schemas.WorkloadUpdateRequest").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.TrainerWorkloadResponse.properties.years").exists())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.bearerFormat").value("JWT"))
                .andExpect(jsonPath("$.paths['/api/trainer-workloads/{username}'].get.security[0].bearerAuth").exists())
                .andExpect(jsonPath("$.paths['/api/trainer-workloads/{username}'].get.responses['401']").exists())
                .andExpect(jsonPath("$.paths['/api/trainer-workloads/{username}'].get.responses['403']").exists())
                .andExpect(jsonPath("$.paths['/api/trainer-workloads/{username}'].get.parameters[?(@.name=='X-Transaction-Id')]")
                        .exists())
                .andExpect(jsonPath("$.paths['/api/trainer-workloads/{username}'].get.responses['200'].headers['X-Transaction-Id']")
                        .exists())
                .andExpect(jsonPath("$.paths['/api/trainer-workloads/{username}'].get.responses['401'].headers['X-Transaction-Id']")
                        .exists());
    }
}
