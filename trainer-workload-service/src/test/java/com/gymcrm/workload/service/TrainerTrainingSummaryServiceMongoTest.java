package com.gymcrm.workload.service;

import com.gymcrm.workload.config.MongoConfig;
import com.gymcrm.workload.domain.ActionType;
import com.gymcrm.workload.domain.TrainerTrainingSummary;
import com.gymcrm.workload.dto.WorkloadUpdateRequest;
import com.gymcrm.testsupport.mongo.EmbeddedTestMongo;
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
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import static com.gymcrm.workload.support.Concurrently.runTogether;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * El servicio de punta a punta contra un Mongo real dentro de la JVM: lo que queda guardado de verdad despues de cada
 * aviso, la idempotencia con mensajes repetidos y, sobre todo, la concurrencia con VARIOS HILOS reales sobre el mismo
 * trainer (incluido uno que todavia no existe): ninguna suma se pierde ni se cuenta dos veces.
 */
@DataMongoTest
@Import({MongoConfig.class, TrainerTrainingSummaryServiceImpl.class})
@ImportAutoConfiguration(ValidationAutoConfiguration.class)
class TrainerTrainingSummaryServiceMongoTest {

    private static final YearMonth OCTOBER = YearMonth.of(2026, 10);
    private static final LocalDate DATE = LocalDate.of(2026, 10, 16);
    private static final EmbeddedTestMongo MONGO = EmbeddedTestMongo.start();

    @DynamicPropertySource
    static void mongo(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> MONGO.uri("service"));
    }

    @AfterAll
    static void stopMongo() {
        MONGO.close();
    }

    @Autowired
    private TrainerTrainingSummaryService service;
    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    void cleanCollection() {
        mongoTemplate.dropCollection(TrainerTrainingSummary.class);
    }

    private static WorkloadUpdateRequest request(String username, ActionType action, int minutes, LocalDate date) {
        return new WorkloadUpdateRequest(username, "John", "Doe", true, date, minutes, action);
    }

    private static WorkloadUpdateRequest add(int minutes) {
        return request("John.Doe", ActionType.ADD, minutes, DATE);
    }

    private TrainerTrainingSummary stored(String username) {
        return mongoTemplate.findById(username, TrainerTrainingSummary.class);
    }

    @Test
    @DisplayName("el primer aviso de un trainer crea su documento con el anio, el mes y la duracion")
    void primerAviso_creaElDocumento() {
        assertThat(service.updateWorkload(add(60), "ID:1")).isEqualTo(WorkloadUpdateResult.APPLIED);

        Document raw = mongoTemplate.getCollection(TrainerTrainingSummary.COLLECTION).find().first();
        assertThat(raw.getString("_id")).isEqualTo("John.Doe");
        assertThat(raw.get("status")).isEqualTo(true);
        Document year = raw.getList("years", Document.class).get(0);
        assertThat(year.getInteger("year")).isEqualTo(2026);
        Document month = year.getList("months", Document.class).get(0);
        assertThat(month.getInteger("month")).isEqualTo(10);
        assertThat(month.getInteger("trainingSummaryDuration")).isEqualTo(60);
        assertThat(raw.getList("processedMessageIds", String.class)).containsExactly("ID:1");
    }

    @Test
    @DisplayName("los avisos siguientes suman en el mismo mes, y un mes o anio nuevo se agregan aparte")
    void avisosSiguientes_acumulanYAgreganPeriodos() {
        service.updateWorkload(add(60), "ID:1");
        service.updateWorkload(add(30), "ID:2");
        service.updateWorkload(request("John.Doe", ActionType.ADD, 20, LocalDate.of(2026, 11, 2)), "ID:3");
        service.updateWorkload(request("John.Doe", ActionType.ADD, 15, LocalDate.of(2027, 1, 9)), "ID:4");

        TrainerTrainingSummary summary = stored("John.Doe");
        assertThat(summary.minutesOf(OCTOBER)).isEqualTo(90);
        assertThat(summary.minutesOf(YearMonth.of(2026, 11))).isEqualTo(20);
        assertThat(summary.minutesOf(YearMonth.of(2027, 1))).isEqualTo(15);
        assertThat(mongoTemplate.count(new Query(), TrainerTrainingSummary.class)).isEqualTo(1);
    }

    @Test
    @DisplayName("DELETE resta del mes guardado; y uno de un trainer desconocido no crea ningun documento")
    void delete_restaYNoCreaDocumentos() {
        service.updateWorkload(add(100), "ID:1");

        service.updateWorkload(request("John.Doe", ActionType.DELETE, 40, DATE), "ID:2");
        WorkloadUpdateResult ignored = service.updateWorkload(
                request("Nadie.Conocido", ActionType.DELETE, 40, DATE), "ID:3");

        assertThat(stored("John.Doe").minutesOf(OCTOBER)).isEqualTo(60);
        assertThat(ignored).isEqualTo(WorkloadUpdateResult.IGNORED);
        assertThat(stored("Nadie.Conocido")).isNull();
    }

    @Test
    @DisplayName("si un DELETE deja el mes en cero, el mes desaparece del documento pero el trainer queda")
    void deleteQueVaciaElMes_quitaElMesYConservaAlTrainer() {
        service.updateWorkload(add(60), "ID:1");

        service.updateWorkload(request("John.Doe", ActionType.DELETE, 60, DATE), "ID:2");

        TrainerTrainingSummary summary = stored("John.Doe");
        assertThat(summary).isNotNull();
        assertThat(summary.getYears()).isEmpty();
        assertThat(service.getMonthlyWorkload("John.Doe", 2026, 10).trainingSummaryDuration()).isZero();
    }

    @Test
    @DisplayName("un DELETE entregado dos veces tampoco resta dos veces")
    void deleteRepetido_noRestaDosVeces() {
        service.updateWorkload(add(100), "ID:1");
        service.updateWorkload(request("John.Doe", ActionType.DELETE, 30, DATE), "ID:2");

        service.updateWorkload(request("John.Doe", ActionType.DELETE, 30, DATE), "ID:2");

        assertThat(stored("John.Doe").minutesOf(OCTOBER)).isEqualTo(70);
    }

    @Test
    @DisplayName("el ultimo aviso manda: se actualizan el nombre y el estado del trainer")
    void elUltimoAvisoManda_actualizaNombreYEstado() {
        service.updateWorkload(add(60), "ID:1");

        service.updateWorkload(new WorkloadUpdateRequest("John.Doe", "Johnny", "Doe-Smith", false, DATE, 10,
                ActionType.ADD), "ID:2");

        TrainerTrainingSummary summary = stored("John.Doe");
        assertThat(summary.getFirstName()).isEqualTo("Johnny");
        assertThat(summary.getLastName()).isEqualTo("Doe-Smith");
        assertThat(summary.isActive()).isFalse();
        assertThat(service.findByName("John", "Doe")).isEmpty();
        assertThat(service.findByName("Johnny", "Doe-Smith")).hasSize(1);
    }

    @Test
    @DisplayName("el mismo mensaje entregado dos veces se aplica una sola")
    void mensajeRepetido_seAplicaUnaSolaVez() {
        service.updateWorkload(add(60), "ID:1");

        WorkloadUpdateResult replay = service.updateWorkload(add(60), "ID:1");

        assertThat(replay).isEqualTo(WorkloadUpdateResult.DUPLICATE);
        assertThat(stored("John.Doe").minutesOf(OCTOBER)).isEqualTo(60);
    }

    @Test
    @DisplayName("el documento solo recuerda los ultimos mensajes: no crece sin limite")
    void marcasDeMensajes_estanAcotadas() {
        int total = TrainerTrainingSummary.MAX_REMEMBERED_MESSAGES + 10;
        for (int i = 0; i < total; i++) {
            service.updateWorkload(add(1), "ID:" + i);
        }

        Document raw = mongoTemplate.getCollection(TrainerTrainingSummary.COLLECTION).find().first();
        assertThat(raw.getList("processedMessageIds", String.class))
                .hasSize(TrainerTrainingSummary.MAX_REMEMBERED_MESSAGES);
        assertThat(stored("John.Doe").minutesOf(OCTOBER)).isEqualTo(total);
    }

    @Test
    @DisplayName("las consultas leen lo que dejaron los avisos, y buscan por nombre y apellido")
    void consultas_leenLoGuardado() {
        service.updateWorkload(add(60), "ID:1");
        service.updateWorkload(request("John.Doe2", ActionType.ADD, 10, DATE), "ID:2");

        assertThat(service.getWorkload("John.Doe").years()).hasSize(1);
        assertThat(service.getMonthlyWorkload("John.Doe", 2026, 10).trainingSummaryDuration()).isEqualTo(60);
        assertThat(service.findByName("John", "Doe")).extracting(response -> response.trainerUsername())
                .containsExactly("John.Doe", "John.Doe2");
    }

    // ---- concurrencia con hilos reales ----

    @Test
    @DisplayName("varios avisos simultaneos de un trainer NUEVO: no se pierde ninguna suma y queda un solo documento")
    void avisosSimultaneos_deUnTrainerNuevo_noPierdenSumas() throws Exception {
        List<Callable<WorkloadUpdateResult>> tasks = new ArrayList<>();
        for (int i = 1; i <= 8; i++) {
            String messageId = "ID:" + i;
            tasks.add(() -> service.updateWorkload(add(10), messageId));
        }

        List<WorkloadUpdateResult> results = runTogether(tasks);

        assertThat(results).containsOnly(WorkloadUpdateResult.APPLIED);
        assertThat(mongoTemplate.count(new Query(), TrainerTrainingSummary.class)).isEqualTo(1);
        assertThat(stored("John.Doe").minutesOf(OCTOBER)).isEqualTo(80);
    }

    @Test
    @DisplayName("varios avisos simultaneos de un trainer EXISTENTE: ninguna suma se pisa")
    void avisosSimultaneos_deUnTrainerExistente_noPierdenSumas() throws Exception {
        service.updateWorkload(add(100), "ID:0");
        List<Callable<WorkloadUpdateResult>> tasks = new ArrayList<>();
        for (int i = 1; i <= 8; i++) {
            String messageId = "ID:" + i;
            tasks.add(() -> service.updateWorkload(add(10), messageId));
        }

        runTogether(tasks);

        assertThat(stored("John.Doe").minutesOf(OCTOBER)).isEqualTo(180);
    }

    @Test
    @DisplayName("el MISMO mensaje entregado a varios hilos a la vez se aplica exactamente una vez")
    void mismoMensajeSimultaneo_seAplicaUnaSolaVez() throws Exception {
        List<Callable<WorkloadUpdateResult>> tasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            tasks.add(() -> service.updateWorkload(add(60), "ID:mismo"));
        }

        List<WorkloadUpdateResult> results = runTogether(tasks);

        assertThat(results.stream().filter(result -> result == WorkloadUpdateResult.APPLIED)).hasSize(1);
        assertThat(results.stream().filter(result -> result == WorkloadUpdateResult.DUPLICATE)).hasSize(5);
        assertThat(stored("John.Doe").minutesOf(OCTOBER)).isEqualTo(60);
    }

    @Test
    @DisplayName("ADD y DELETE simultaneos sobre el mismo trainer dejan el total exacto")
    void addYDeleteSimultaneos_dejanElTotalExacto() throws Exception {
        service.updateWorkload(add(500), "ID:base");
        List<Callable<WorkloadUpdateResult>> tasks = new ArrayList<>();
        for (int i = 1; i <= 4; i++) {
            String addId = "ID:add" + i;
            String deleteId = "ID:del" + i;
            tasks.add(() -> service.updateWorkload(add(20), addId));
            tasks.add(() -> service.updateWorkload(request("John.Doe", ActionType.DELETE, 10, DATE), deleteId));
        }

        runTogether(tasks);

        // 500 + 4 * 20 - 4 * 10 = 540
        assertThat(stored("John.Doe").minutesOf(OCTOBER)).isEqualTo(540);
    }

    @Test
    @DisplayName("trainers distintos no se afectan entre si")
    void trainersDistintos_noSeAfectan() throws Exception {
        List<Callable<WorkloadUpdateResult>> tasks = new ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            String username = "Trainer." + (i % 3);
            String messageId = "ID:" + i;
            tasks.add(() -> service.updateWorkload(request(username, ActionType.ADD, 10, DATE), messageId));
        }

        runTogether(tasks);

        for (int t = 0; t < 3; t++) {
            assertThat(stored("Trainer." + t).minutesOf(OCTOBER)).isEqualTo(20);
        }
    }
}
