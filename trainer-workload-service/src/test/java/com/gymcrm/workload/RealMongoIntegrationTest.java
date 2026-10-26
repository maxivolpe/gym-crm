package com.gymcrm.workload;

import com.gymcrm.workload.config.MongoConfig;
import com.gymcrm.workload.config.MongoIndexInitializer;
import com.gymcrm.workload.domain.ActionType;
import com.gymcrm.workload.domain.TrainerTrainingSummary;
import com.gymcrm.workload.dto.WorkloadUpdateRequest;
import com.gymcrm.workload.repository.TrainerTrainingSummaryRepository;
import com.gymcrm.workload.service.TrainerTrainingSummaryService;
import com.gymcrm.workload.service.TrainerTrainingSummaryServiceImpl;
import com.gymcrm.workload.service.WorkloadUpdateResult;
import com.mongodb.ExplainVerbosity;
import com.mongodb.client.MongoClients;
import org.bson.Document;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.health.Status;
import org.springframework.boot.actuate.data.mongo.MongoHealthIndicator;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.test.autoconfigure.data.mongo.DataMongoTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;

import static com.gymcrm.workload.support.Concurrently.runTogether;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Las mismas garantias que prueban los tests con el Mongo en memoria, pero contra un {@code mongod} REAL. Existe porque el
 * servidor en memoria es una reimplementacion: no construye los indices (solo guarda su definicion), no entiende el comando
 * {@code hello} del health de Spring Boot y no permite ver el plan de ejecucion. Aca se verifica de verdad que el indice
 * compuesto lo usa la busqueda por nombre y apellido, que el health da UP, y que la concurrencia optimista y la
 * idempotencia se comportan igual con el motor real.
 *
 * <p><b>Es opcional</b>: solo corre si la variable de entorno {@code MONGODB_TEST_URI} apunta a un servidor (por ejemplo
 * {@code mongodb://localhost:27017}, SIN nombre de base: el test crea la suya, de nombre unico, y la borra al terminar). Sin
 * ella se omite y el build no depende de nada externo (FIRST: repetible en cualquier maquina).</p>
 *
 * <pre>MONGODB_TEST_URI=mongodb://localhost:27017 mvn -pl trainer-workload-service test -Dtest=RealMongoIntegrationTest</pre>
 */
@EnabledIfEnvironmentVariable(named = "MONGODB_TEST_URI", matches = ".+")
@DataMongoTest(properties = "gymcrm.workload.mongo.ensure-indexes=true")
@Import({MongoConfig.class, MongoIndexInitializer.class, TrainerTrainingSummaryServiceImpl.class})
@ImportAutoConfiguration(ValidationAutoConfiguration.class)
class RealMongoIntegrationTest {

    private static final String DATABASE = "gymcrm_it_" + UUID.randomUUID().toString().replace("-", "");
    private static final YearMonth OCTOBER = YearMonth.of(2026, 10);
    private static final LocalDate DATE = LocalDate.of(2026, 10, 16);

    @DynamicPropertySource
    static void mongo(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> System.getenv("MONGODB_TEST_URI").replaceAll("/+$", "") + "/" + DATABASE);
    }

    @Autowired
    private MongoTemplate mongoTemplate;
    @Autowired
    private TrainerTrainingSummaryService service;
    @Autowired
    private TrainerTrainingSummaryRepository repository;

    @BeforeEach
    void cleanCollection() {
        mongoTemplate.remove(new Query(), TrainerTrainingSummary.class);
    }

    @AfterAll
    static void dropDatabase() {
        MongoClients.create(System.getenv("MONGODB_TEST_URI")).getDatabase(DATABASE).drop();
    }

    private static WorkloadUpdateRequest add(String username, int minutes) {
        return new WorkloadUpdateRequest(username, "Carla", "Perez", true, DATE, minutes, ActionType.ADD);
    }

    // ---- indices ----

    @Test
    @DisplayName("el indice compuesto (firstName, lastName) existe en el servidor real")
    void elIndiceExiste() {
        List<IndexInfo> indexes = mongoTemplate.indexOps(TrainerTrainingSummary.class).getIndexInfo();

        assertThat(indexes).extracting(IndexInfo::getName).contains("_id_", TrainerTrainingSummary.NAME_INDEX);
    }

    @Test
    @DisplayName("la busqueda por nombre y apellido USA el indice (IXSCAN); por apellido solo no (el indice empieza por nombre)")
    void laBusquedaPorNombreUsaElIndice() {
        for (int i = 0; i < 20; i++) {
            service.updateWorkload(add("trainer." + i, 10), "ID:" + i);
        }

        String byName = winningPlan(new Document("firstName", "Carla").append("lastName", "Perez"));
        String byLastNameOnly = winningPlan(new Document("lastName", "Perez"));

        assertThat(byName).contains("IXSCAN").contains(TrainerTrainingSummary.NAME_INDEX).doesNotContain("COLLSCAN");
        assertThat(byLastNameOnly).contains("COLLSCAN");
    }

    @Test
    @DisplayName("la busqueda por username usa el indice del _id")
    void laBusquedaPorUsernameUsaElId() {
        service.updateWorkload(add("trainer.uno", 10), "ID:1");

        assertThat(winningPlan(new Document("_id", "trainer.uno"))).contains("IXSCAN").contains("_id_");
    }

    /** La parte del plan ganador del explain (el plan de rechazo, si lo hay, queda afuera). */
    private String winningPlan(Document filter) {
        Document explain = mongoTemplate.getCollection(TrainerTrainingSummary.COLLECTION).find(filter)
                .explain(ExplainVerbosity.QUERY_PLANNER);
        Document planner = (Document) explain.get("queryPlanner");
        return ((Document) planner.get("winningPlan")).toJson();
    }

    // ---- salud ----

    @Test
    @DisplayName("el health indicator de Spring Boot (comando hello) da UP contra un servidor real")
    void elHealthDaUp() {
        assertThat(new MongoHealthIndicator(mongoTemplate).health().getStatus()).isEqualTo(Status.UP);
    }

    // ---- el documento ----

    @Test
    @DisplayName("el documento tiene los tipos del enunciado: status boolean, duracion numerica, sin campo _class")
    void tiposDelDocumento() {
        service.updateWorkload(add("trainer.uno", 60), "ID:1");

        Document raw = mongoTemplate.getCollection(TrainerTrainingSummary.COLLECTION).find().first();

        assertThat(raw.get("status")).isInstanceOf(Boolean.class);
        Document month = raw.getList("years", Document.class).get(0).getList("months", Document.class).get(0);
        assertThat(month.get("trainingSummaryDuration")).isInstanceOf(Number.class).isEqualTo(60);
        assertThat(raw.keySet()).doesNotContain("_class");
    }

    // ---- concurrencia e idempotencia con el motor real ----

    @Test
    @DisplayName("dos escritores con la misma lectura: el segundo falla por version; dos altas iguales: clave duplicada")
    void choquesDeEscrituraRealesSeDetectan() {
        TrainerTrainingSummary first = new TrainerTrainingSummary("trainer.uno", "Carla", "Perez", true);
        repository.save(first);
        TrainerTrainingSummary a = repository.findByUsername("trainer.uno").orElseThrow();
        TrainerTrainingSummary b = repository.findByUsername("trainer.uno").orElseThrow();
        a.addMinutes(OCTOBER, 60);
        repository.save(a);
        b.addMinutes(OCTOBER, 30);

        assertThatThrownBy(() -> repository.save(b)).isInstanceOf(OptimisticLockingFailureException.class);
        assertThatThrownBy(() -> repository.save(new TrainerTrainingSummary("trainer.uno", "Carla", "Perez", true)))
                .isInstanceOf(DuplicateKeyException.class);
        assertThat(repository.findByUsername("trainer.uno").orElseThrow().minutesOf(OCTOBER)).isEqualTo(60);
    }

    @Test
    @DisplayName("8 avisos simultaneos de un trainer NUEVO contra el servidor real: ninguna suma se pierde")
    void avisosSimultaneosNoPierdenSumas() throws Exception {
        List<Callable<WorkloadUpdateResult>> tasks = new ArrayList<>();
        for (int i = 1; i <= 8; i++) {
            String messageId = "ID:" + i;
            tasks.add(() -> service.updateWorkload(add("trainer.uno", 10), messageId));
        }

        List<WorkloadUpdateResult> results = runTogether(tasks);

        assertThat(results).containsOnly(WorkloadUpdateResult.APPLIED);
        assertThat(repository.findByUsername("trainer.uno").orElseThrow().minutesOf(OCTOBER)).isEqualTo(80);
    }

    @Test
    @DisplayName("el mismo mensaje en 6 hilos a la vez se aplica exactamente una vez, tambien con el servidor real")
    void mismoMensajeSimultaneoSeAplicaUnaVez() throws Exception {
        List<Callable<WorkloadUpdateResult>> tasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            tasks.add(() -> service.updateWorkload(add("trainer.uno", 60), "ID:mismo"));
        }

        List<WorkloadUpdateResult> results = runTogether(tasks);

        assertThat(results.stream().filter(result -> result == WorkloadUpdateResult.APPLIED)).hasSize(1);
        assertThat(repository.findByUsername("trainer.uno").orElseThrow().minutesOf(OCTOBER)).isEqualTo(60);
    }
}
