package com.gymcrm.workload.service;

import com.gymcrm.workload.config.MongoConfig;
import com.gymcrm.workload.domain.ActionType;
import com.gymcrm.workload.dto.WorkloadUpdateRequest;
import com.gymcrm.testsupport.mongo.EmbeddedTestMongo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.test.autoconfigure.data.mongo.DataMongoTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Duration;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Manejo de errores cuando la base se cae DE VERDAD: el servidor de Mongo se apaga con el servicio ya funcionando.
 * Verifica que el fallo es rapido (el timeout configurado, no los 30 s del driver) y que llega como una de las
 * excepciones que {@code GlobalExceptionHandler} responde con 503; en la cola, esa excepcion hace que el aviso se
 * reintente y no se pierda.
 */
@DataMongoTest(properties = "gymcrm.workload.mongo.server-selection-timeout=700ms")
@Import({MongoConfig.class, TrainerTrainingSummaryServiceImpl.class})
@ImportAutoConfiguration(ValidationAutoConfiguration.class)
class TrainerTrainingSummaryServiceMongoDownTest {

    private static final EmbeddedTestMongo MONGO = EmbeddedTestMongo.start();

    @DynamicPropertySource
    static void mongo(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> MONGO.uri("down"));
    }

    @Autowired
    private TrainerTrainingSummaryService service;

    private static WorkloadUpdateRequest add() {
        return new WorkloadUpdateRequest("John.Doe", "John", "Doe", true, LocalDate.of(2026, 10, 16), 60,
                ActionType.ADD);
    }

    @Test
    @DisplayName("con la base caida, procesar un aviso y consultar fallan rapido con un error de base no disponible")
    void baseCaida_fallaRapidoConUnErrorQueSeTraduceA503() {
        service.updateWorkload(add(), "ID:1");
        MONGO.close();

        long startedAt = System.nanoTime();
        assertThatThrownBy(() -> service.updateWorkload(add(), "ID:2")).isInstanceOfAny(
                DataAccessResourceFailureException.class, QueryTimeoutException.class,
                TransientDataAccessResourceException.class);
        assertThatThrownBy(() -> service.getWorkload("John.Doe")).isInstanceOfAny(
                DataAccessResourceFailureException.class, QueryTimeoutException.class,
                TransientDataAccessResourceException.class);
        Duration elapsed = Duration.ofNanos(System.nanoTime() - startedAt);

        // Dos operaciones, cada una con su timeout de ~0,7 s: muy lejos de los 30 s por defecto del driver.
        assertThat(elapsed).isLessThan(Duration.ofSeconds(10));
    }
}
