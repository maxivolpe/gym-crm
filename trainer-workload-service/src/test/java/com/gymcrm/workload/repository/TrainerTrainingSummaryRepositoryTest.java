package com.gymcrm.workload.repository;

import com.gymcrm.workload.config.MongoConfig;
import com.gymcrm.workload.domain.TrainerTrainingSummary;
import com.gymcrm.workload.domain.YearSummary;
import com.gymcrm.testsupport.mongo.EmbeddedTestMongo;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.test.autoconfigure.data.mongo.DataMongoTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * El repositorio contra un Mongo real dentro de la JVM: buscar y actualizar por username (punto 2 del enunciado), el
 * control de concurrencia que evita pisar cambios ajenos, y la busqueda por nombre y apellido.
 */
@DataMongoTest
@Import(MongoConfig.class)
@ImportAutoConfiguration(ValidationAutoConfiguration.class)
class TrainerTrainingSummaryRepositoryTest {

    private static final YearMonth OCTOBER = YearMonth.of(2026, 10);
    private static final EmbeddedTestMongo MONGO = EmbeddedTestMongo.start();

    @DynamicPropertySource
    static void mongo(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> MONGO.uri("repository"));
    }

    @AfterAll
    static void stopMongo() {
        MONGO.close();
    }

    @Autowired
    private TrainerTrainingSummaryRepository repository;
    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    void cleanCollection() {
        mongoTemplate.dropCollection(TrainerTrainingSummary.class);
    }

    private static TrainerTrainingSummary trainer(String username, String firstName, String lastName) {
        return new TrainerTrainingSummary(username, firstName, lastName, true);
    }

    // ---- buscar por username ----

    @Test
    @DisplayName("busca por username el resumen guardado, con sus anios y meses")
    void findByUsername_devuelveElResumenGuardado() {
        TrainerTrainingSummary john = trainer("John.Doe", "John", "Doe");
        john.addMinutes(OCTOBER, 90);
        repository.save(john);

        Optional<TrainerTrainingSummary> found = repository.findByUsername("John.Doe");

        assertThat(found).isPresent();
        assertThat(found.get().getFirstName()).isEqualTo("John");
        assertThat(found.get().minutesOf(OCTOBER)).isEqualTo(90);
    }

    @Test
    @DisplayName("un username que nunca recibio un aviso no existe")
    void findByUsername_desconocido_devuelveVacio() {
        repository.save(trainer("John.Doe", "John", "Doe"));

        assertThat(repository.findByUsername("Jane.Roe")).isEmpty();
    }

    @Test
    @DisplayName("el username distingue mayusculas: son trainers distintos")
    void findByUsername_distingueMayusculas() {
        repository.save(trainer("John.Doe", "John", "Doe"));

        assertThat(repository.findByUsername("john.doe")).isEmpty();
    }

    // ---- actualizar por username ----

    @Test
    @DisplayName("actualizar un resumen existente conserva un solo documento con los cambios")
    void save_alActualizar_reemplazaElDocumentoDelMismoUsername() {
        repository.save(trainer("John.Doe", "John", "Doe"));

        TrainerTrainingSummary loaded = repository.findByUsername("John.Doe").orElseThrow();
        loaded.addMinutes(OCTOBER, 60);
        loaded.updateTrainerData("Johnny", "Doe", false);
        repository.save(loaded);

        assertThat(mongoTemplate.count(new Query(), TrainerTrainingSummary.class)).isEqualTo(1);
        TrainerTrainingSummary reloaded = repository.findByUsername("John.Doe").orElseThrow();
        assertThat(reloaded.minutesOf(OCTOBER)).isEqualTo(60);
        assertThat(reloaded.getFirstName()).isEqualTo("Johnny");
        assertThat(reloaded.isActive()).isFalse();
    }

    @Test
    @DisplayName("guardar devuelve el documento con la version al dia: 0 al insertar, 1 al actualizar")
    void save_devuelveLaVersionAlDia() {
        TrainerTrainingSummary summary = trainer("John.Doe", "John", "Doe");
        Long versionAfterInsert = repository.save(summary).getVersion();
        summary.addMinutes(OCTOBER, 10);
        Long versionAfterUpdate = repository.save(summary).getVersion();

        assertThat(versionAfterInsert).isZero();
        assertThat(versionAfterUpdate).isEqualTo(1L);
        assertThat(repository.findByUsername("John.Doe").orElseThrow().getVersion()).isEqualTo(1L);
    }

    // ---- concurrencia ----

    @Test
    @DisplayName("dos escritores con la misma lectura: el segundo falla y NO pisa el cambio del primero")
    void save_conUnaLecturaVieja_fallaYNoPierdeElCambioAjeno() {
        repository.save(trainer("John.Doe", "John", "Doe"));
        TrainerTrainingSummary firstWriter = repository.findByUsername("John.Doe").orElseThrow();
        TrainerTrainingSummary secondWriter = repository.findByUsername("John.Doe").orElseThrow();

        firstWriter.addMinutes(OCTOBER, 60);
        repository.save(firstWriter);
        secondWriter.addMinutes(OCTOBER, 30);

        assertThatThrownBy(() -> repository.save(secondWriter)).isInstanceOf(OptimisticLockingFailureException.class);
        assertThat(repository.findByUsername("John.Doe").orElseThrow().minutesOf(OCTOBER)).isEqualTo(60);
    }

    @Test
    @DisplayName("tras el choque, releer y volver a aplicar el cambio funciona (lo que hace el reintento del servicio)")
    void save_trasReleer_seAplicaElCambio() {
        repository.save(trainer("John.Doe", "John", "Doe"));
        TrainerTrainingSummary stale = repository.findByUsername("John.Doe").orElseThrow();
        TrainerTrainingSummary winner = repository.findByUsername("John.Doe").orElseThrow();
        winner.addMinutes(OCTOBER, 60);
        repository.save(winner);
        stale.addMinutes(OCTOBER, 30);
        assertThatThrownBy(() -> repository.save(stale)).isInstanceOf(OptimisticLockingFailureException.class);

        TrainerTrainingSummary fresh = repository.findByUsername("John.Doe").orElseThrow();
        fresh.addMinutes(OCTOBER, 30);
        repository.save(fresh);

        assertThat(repository.findByUsername("John.Doe").orElseThrow().minutesOf(OCTOBER)).isEqualTo(90);
    }

    @Test
    @DisplayName("dos hilos creando al mismo trainer nuevo: el segundo choca por clave duplicada y no pisa al primero")
    void save_dosAltasDelMismoTrainer_elSegundoFallaPorClaveDuplicada() {
        TrainerTrainingSummary first = trainer("John.Doe", "John", "Doe");
        first.addMinutes(OCTOBER, 60);
        TrainerTrainingSummary second = trainer("John.Doe", "John", "Doe");
        second.addMinutes(OCTOBER, 30);
        repository.save(first);

        assertThatThrownBy(() -> repository.save(second)).isInstanceOf(DuplicateKeyException.class);
        assertThat(repository.findByUsername("John.Doe").orElseThrow().minutesOf(OCTOBER)).isEqualTo(60);
    }

    // ---- buscar por nombre y apellido ----

    @Test
    @DisplayName("busca por nombre y apellido: puede haber varios trainers y salen ordenados por username")
    void findByFirstNameAndLastName_devuelveTodosLosQueCoincidenOrdenados() {
        repository.save(trainer("John.Doe2", "John", "Doe"));
        repository.save(trainer("John.Doe", "John", "Doe"));
        repository.save(trainer("John.Smith", "John", "Smith"));
        repository.save(trainer("Jane.Doe", "Jane", "Doe"));

        List<TrainerTrainingSummary> found = repository.findByFirstNameAndLastNameOrderByUsername("John", "Doe");

        assertThat(found).extracting(TrainerTrainingSummary::getUsername).containsExactly("John.Doe", "John.Doe2");
    }

    @Test
    @DisplayName("sin coincidencias devuelve una lista vacia")
    void findByFirstNameAndLastName_sinCoincidencias_devuelveVacio() {
        repository.save(trainer("John.Doe", "John", "Doe"));

        assertThat(repository.findByFirstNameAndLastNameOrderByUsername("Nadie", "Doe")).isEmpty();
    }

    @Test
    @DisplayName("el nombre y el apellido tienen que coincidir los dos, cada uno en su lugar")
    void findByFirstNameAndLastName_exigeLosDosYEnSuLugar() {
        repository.save(trainer("John.Doe", "John", "Doe"));

        assertThat(repository.findByFirstNameAndLastNameOrderByUsername("John", "Smith")).isEmpty();
        assertThat(repository.findByFirstNameAndLastNameOrderByUsername("Doe", "John")).isEmpty();
    }

    @Test
    @DisplayName("la coincidencia es exacta (distingue mayusculas), que es lo que permite usar el indice")
    void findByFirstNameAndLastName_esExacta() {
        repository.save(trainer("John.Doe", "John", "Doe"));

        assertThat(repository.findByFirstNameAndLastNameOrderByUsername("john", "doe")).isEmpty();
    }

    @Test
    @DisplayName("lo que devuelve la busqueda por nombre es el resumen completo")
    void findByFirstNameAndLastName_devuelveElResumenCompleto() {
        TrainerTrainingSummary john = trainer("John.Doe", "John", "Doe");
        john.addMinutes(OCTOBER, 45);
        repository.save(john);

        TrainerTrainingSummary found = repository.findByFirstNameAndLastNameOrderByUsername("John", "Doe").get(0);

        assertThat(found.minutesOf(OCTOBER)).isEqualTo(45);
        assertThat(found.getYears()).extracting(YearSummary::getYear).containsExactly(2026);
    }
}
