package com.gymcrm.workload;

import com.gymcrm.workload.security.ServiceJwtProperties;
import com.gymcrm.workload.support.TestTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * La aplicacion completa (controller + servicio + base H2 + Swagger) atacada por HTTP, como lo haria
 * gym-crm. Cubre el flujo de punta a punta y el contrato OpenAPI que se publica.
 */
@SpringBootTest
@AutoConfigureMockMvc
class TrainerWorkloadApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ServiceJwtProperties properties;

    private TestTokens tokens;

    private String username;

    @BeforeEach
    void setUp() {
        username = "trainer." + UUID.randomUUID();
        tokens = TestTokens.from(properties);
    }

    @Test
    @DisplayName("flujo completo: ADD, ADD, DELETE parcial y consulta del resumen y de un mes")
    void flujoCompleto() throws Exception {
        notice("2026-10-16", 60, "ADD").andExpect(status().isOk());
        notice("2026-10-30", 45, "ADD").andExpect(status().isOk());
        notice("2026-11-02", 30, "ADD").andExpect(status().isOk());
        notice("2026-10-20", 15, "DELETE").andExpect(status().isOk());

        mockMvc.perform(get("/api/trainer-workloads/{username}", username).with(tokens.asReader()))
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

        mockMvc.perform(get("/api/trainer-workloads/{username}/years/2026/months/10", username).with(tokens.asReader()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainingSummaryDuration").value(90));
        mockMvc.perform(get("/api/trainer-workloads/{username}/years/2026/months/12", username).with(tokens.asReader()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainingSummaryDuration").value(0));
    }

    @Test
    @DisplayName("un trainer que nunca recibio avisos responde 404, no 500")
    void trainerDesconocido_responde404() throws Exception {
        mockMvc.perform(get("/api/trainer-workloads/{username}", username).with(tokens.asReader()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/trainer-workloads/{username}/years/2026/months/10", username).with(tokens.asReader()))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("el contrato OpenAPI publica los 3 endpoints, sus esquemas y la seguridad Bearer")
    void contratoOpenApi_publicaLosEndpoints() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/trainer-workloads'].post.summary").value("Update trainer workload"))
                .andExpect(jsonPath("$.paths['/api/trainer-workloads'].post.responses['200']").exists())
                .andExpect(jsonPath("$.paths['/api/trainer-workloads'].post.responses['400']").exists())
                .andExpect(jsonPath("$.paths['/api/trainer-workloads/{username}'].get.responses['404']").exists())
                .andExpect(jsonPath("$.paths['/api/trainer-workloads/{username}/years/{year}/months/{month}'].get")
                        .exists())
                .andExpect(jsonPath("$.components.schemas.WorkloadUpdateRequest.properties.actionType.enum[0]")
                        .value("ADD"))
                .andExpect(jsonPath("$.components.schemas.WorkloadUpdateRequest.properties.isActive").exists())
                .andExpect(jsonPath("$.components.schemas.TrainerWorkloadResponse.properties.years").exists())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.bearerFormat").value("JWT"))
                .andExpect(jsonPath("$.paths['/api/trainer-workloads'].post.security[0].bearerAuth").exists())
                .andExpect(jsonPath("$.paths['/api/trainer-workloads'].post.responses['401']").exists())
                .andExpect(jsonPath("$.paths['/api/trainer-workloads'].post.responses['403']").exists())
                .andExpect(jsonPath("$.paths['/api/trainer-workloads/{username}'].get.responses['401']").exists())
                .andExpect(jsonPath("$.paths['/api/trainer-workloads'].post.parameters[?(@.name=='X-Transaction-Id')]").exists())
                .andExpect(jsonPath("$.paths['/api/trainer-workloads'].post.responses['200'].headers['X-Transaction-Id']").exists())
                .andExpect(jsonPath("$.paths['/api/trainer-workloads'].post.responses['401'].headers['X-Transaction-Id']").exists());
    }

    private org.springframework.test.web.servlet.ResultActions notice(String date, int minutes, String action)
            throws Exception {
        String body = """
                {"trainerUsername":"%s","trainerFirstName":"John","trainerLastName":"Doe","isActive":true,
                 "trainingDate":"%s","trainingDuration":%d,"actionType":"%s"}""".formatted(username, date, minutes, action);
        return mockMvc.perform(post("/api/trainer-workloads").with(tokens.asWriter()).contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
