package com.gymcrm.workload.domain;

import com.gymcrm.workload.config.MongoConfig;
import com.gymcrm.testsupport.mongo.EmbeddedTestMongo;
import jakarta.validation.ConstraintViolationException;
import org.bson.Document;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.test.autoconfigure.data.mongo.DataMongoTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Como queda el documento DE VERDAD en MongoDB (se lee en crudo, sin pasar por el mapeo de Spring) y que pasa al
 * leerlo de vuelta: los nombres y los tipos del enunciado (status boolean, la duracion un numero), sin campos de mas, y
 * la validacion que frena un documento invalido antes de que llegue a la base.
 */
@DataMongoTest
@Import(MongoConfig.class)
@ImportAutoConfiguration(ValidationAutoConfiguration.class)
class TrainerTrainingSummaryMongoMappingTest {

    private static final EmbeddedTestMongo MONGO = EmbeddedTestMongo.start();

    @DynamicPropertySource
    static void mongo(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> MONGO.uri("mapping"));
    }

    @AfterAll
    static void stopMongo() {
        MONGO.close();
    }

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    void cleanCollection() {
        mongoTemplate.dropCollection(TrainerTrainingSummary.class);
    }

    private TrainerTrainingSummary johnWithTwoYears() {
        TrainerTrainingSummary summary = new TrainerTrainingSummary("John.Doe", "John", "Doe", true);
        summary.addMinutes(YearMonth.of(2026, 10), 90);
        summary.addMinutes(YearMonth.of(2026, 11), 45);
        summary.addMinutes(YearMonth.of(2027, 1), 30);
        return summary;
    }

    private Document rawDocument() {
        return mongoTemplate.getCollection(TrainerTrainingSummary.COLLECTION).find().first();
    }

    @Test
    @DisplayName("el documento guardado tiene la estructura y los tipos del enunciado")
    void elDocumentoTieneLaEstructuraDelEnunciado() {
        mongoTemplate.save(johnWithTwoYears());

        Document stored = rawDocument();

        assertThat(stored.getString("_id")).isEqualTo("John.Doe");
        assertThat(stored.getString("firstName")).isEqualTo("John");
        assertThat(stored.getString("lastName")).isEqualTo("Doe");
        assertThat(stored.get("status")).isInstanceOf(Boolean.class).isEqualTo(true);

        List<Document> years = stored.getList("years", Document.class);
        assertThat(years).extracting(year -> year.getInteger("year")).containsExactly(2026, 2027);
        List<Document> months2026 = years.get(0).getList("months", Document.class);
        assertThat(months2026).extracting(month -> month.getInteger("month")).containsExactly(10, 11);
        // "Trainings summary duration have a number type" (Note 3).
        assertThat(months2026.get(0).get("trainingSummaryDuration")).isInstanceOf(Number.class).isEqualTo(90);
        assertThat(months2026.get(1).get("trainingSummaryDuration")).isEqualTo(45);
    }

    @Test
    @DisplayName("el documento no trae el campo _class de Spring Data ni nombres de clases Java")
    void sinCampoClass() {
        mongoTemplate.save(johnWithTwoYears());

        Document stored = rawDocument();

        assertThat(stored.keySet()).doesNotContain("_class", "active", "username");
        assertThat(stored.keySet()).containsExactlyInAnyOrder("_id", "firstName", "lastName", "status", "years",
                "processedMessageIds", "version");
        assertThat(stored.getList("years", Document.class).get(0).keySet()).containsExactlyInAnyOrder("year", "months");
    }

    @Test
    @DisplayName("se lee de vuelta igual a como se guardo")
    void roundTrip_devuelveLoMismo() {
        mongoTemplate.save(johnWithTwoYears());

        TrainerTrainingSummary loaded = mongoTemplate.findById("John.Doe", TrainerTrainingSummary.class);

        assertThat(loaded).isNotNull();
        assertThat(loaded.getFirstName()).isEqualTo("John");
        assertThat(loaded.isActive()).isTrue();
        assertThat(loaded.minutesOf(YearMonth.of(2026, 10))).isEqualTo(90);
        assertThat(loaded.minutesOf(YearMonth.of(2026, 11))).isEqualTo(45);
        assertThat(loaded.minutesOf(YearMonth.of(2027, 1))).isEqualTo(30);
        assertThat(loaded.getYears()).extracting(YearSummary::getYear).containsExactly(2026, 2027);
    }

    @Test
    @DisplayName("lo que se lee de Mongo se puede seguir modificando con las reglas del agregado")
    void unDocumentoLeidoSeSigueActualizando() {
        mongoTemplate.save(johnWithTwoYears());

        TrainerTrainingSummary loaded = mongoTemplate.findById("John.Doe", TrainerTrainingSummary.class);
        loaded.addMinutes(YearMonth.of(2026, 10), 10);
        loaded.addMinutes(YearMonth.of(2028, 5), 15);
        mongoTemplate.save(loaded);

        TrainerTrainingSummary reloaded = mongoTemplate.findById("John.Doe", TrainerTrainingSummary.class);
        assertThat(reloaded.minutesOf(YearMonth.of(2026, 10))).isEqualTo(100);
        assertThat(reloaded.getYears()).extracting(YearSummary::getYear).containsExactly(2026, 2027, 2028);
    }

    @Test
    @DisplayName("la version arranca en 0 al insertar y sube en cada guardado")
    void laVersionAvanzaEnCadaGuardado() {
        TrainerTrainingSummary saved = mongoTemplate.save(johnWithTwoYears());
        assertThat(saved.getVersion()).isZero();

        saved.addMinutes(YearMonth.of(2026, 10), 5);
        TrainerTrainingSummary savedAgain = mongoTemplate.save(saved);

        assertThat(savedAgain.getVersion()).isEqualTo(1L);
        assertThat(rawDocument().get("version")).isEqualTo(1L);
    }

    @Test
    @DisplayName("un documento invalido no llega a la base: la validacion lo frena antes de guardar")
    void documentoInvalido_noSeGuarda() {
        TrainerTrainingSummary tooLong = new TrainerTrainingSummary("John.Doe", "J".repeat(256), "Doe", true);

        assertThatThrownBy(() -> mongoTemplate.save(tooLong)).isInstanceOf(ConstraintViolationException.class);
        assertThat(mongoTemplate.count(new org.springframework.data.mongodb.core.query.Query(),
                TrainerTrainingSummary.class)).isZero();
    }
}
