package com.gymcrm.workload;

import com.gymcrm.workload.domain.ActionType;
import com.gymcrm.workload.dto.WorkloadUpdateRequest;
import com.gymcrm.workload.security.ServiceJwtProperties;
import com.gymcrm.workload.service.TrainerTrainingSummaryService;
import com.gymcrm.testsupport.mongo.EmbeddedTestMongo;
import com.gymcrm.workload.support.TestTokens;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Manejo de errores de punta a punta cuando MongoDB se cae y vuelve CON LA APLICACION COMPLETA corriendo: la API responde
 * 503 (nunca un 500, nunca el mensaje de la base), y cuando la base vuelve el servicio se recupera
 * solo, sin reiniciarlo. Usa su propio servidor Mongo (el de los demas tests es compartido y no se puede apagar).
 */
@SpringBootTest(properties = "gymcrm.workload.mongo.server-selection-timeout=500ms")
@AutoConfigureMockMvc
class MongoUnavailableIntegrationTest {

    private static final EmbeddedTestMongo MONGO = EmbeddedTestMongo.start();
    private static final String SUMMARY = "/api/trainer-workloads/Carlos.Diaz";

    @DynamicPropertySource
    static void mongo(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> MONGO.uri("unavailable"));
    }

    @AfterAll
    static void stopMongo() {
        MONGO.close();
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ServiceJwtProperties properties;
    @Autowired
    private TrainerTrainingSummaryService service;

    @Test
    @DisplayName("con la base caida la API responde 503 con Retry-After y sin filtrar nada; al volver, se recupera sola")
    void baseCaida_responde503YSeRecuperaSola() throws Exception {
        TestTokens tokens = TestTokens.from(properties);
        service.updateWorkload(new WorkloadUpdateRequest("Carlos.Diaz", "Carlos", "Diaz", true,
                LocalDate.of(2026, 10, 16), 60, ActionType.ADD), "ID:antes-de-la-caida");
        mockMvc.perform(get(SUMMARY).with(tokens.asReader())).andExpect(status().isOk());

        MONGO.close();

        mockMvc.perform(get(SUMMARY).with(tokens.asReader()).header("X-Transaction-Id", "caida-mongo-0001"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "1"))
                .andExpect(header().string("X-Transaction-Id", "caida-mongo-0001"))
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.transactionId").value("caida-mongo-0001"))
                .andExpect(content().string(not(containsString("mongodb"))))
                .andExpect(content().string(not(containsString("localhost"))));
        mockMvc.perform(get("/api/trainer-workloads").param("firstName", "Carlos").param("lastName", "Diaz")
                        .with(tokens.asReader()))
                .andExpect(status().isServiceUnavailable());

        MONGO.restart();

        // Sin reiniciar el servicio: cuando el driver vuelve a ver al servidor, las consultas vuelven a funcionar. La
        // base volvio vacia (vive en memoria), asi que ahora el trainer no existe: 404, que prueba que la base responde.
        await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofMillis(300)).untilAsserted(() ->
                assertThat(mockMvc.perform(get(SUMMARY).with(tokens.asReader())).andReturn().getResponse().getStatus())
                        .isEqualTo(404));
    }
}
