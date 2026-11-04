package com.gymcrm.workload.config;

import com.gymcrm.workload.domain.TrainerTrainingSummary;
import com.gymcrm.testsupport.mongo.EmbeddedTestMongo;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.test.autoconfigure.data.mongo.DataMongoTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexField;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * "Create index that will help to execute search by Trainer First Name & Trainer Last Name" (Note 1). Contra un servidor
 * Mongo real dentro de la JVM: verifica que, al arrancar, la coleccion queda con el indice compuesto (en ese orden:
 * primero el nombre, despues el apellido) y que repetir el arranque no falla ni duplica nada.
 */
@DataMongoTest(properties = "gymcrm.workload.mongo.ensure-indexes=true")
@Import({MongoConfig.class, MongoIndexInitializer.class})
@ImportAutoConfiguration(ValidationAutoConfiguration.class)
class MongoIndexInitializerTest {

    private static final EmbeddedTestMongo MONGO = EmbeddedTestMongo.start();

    @DynamicPropertySource
    static void mongo(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> MONGO.uri("indexes"));
    }

    @AfterAll
    static void stopMongo() {
        MONGO.close();
    }

    @Autowired
    private MongoTemplate mongoTemplate;
    @Autowired
    private MongoIndexInitializer initializer;

    private List<IndexInfo> indexes() {
        return mongoTemplate.indexOps(TrainerTrainingSummary.class).getIndexInfo();
    }

    @Test
    @DisplayName("al arrancar crea el indice compuesto por nombre y apellido, en ese orden")
    void alArrancar_creaElIndiceDeNombreYApellido() {
        IndexInfo nameIndex = indexes().stream()
                .filter(index -> TrainerTrainingSummary.NAME_INDEX.equals(index.getName()))
                .findFirst().orElseThrow(() -> new AssertionError("falta el indice " + TrainerTrainingSummary.NAME_INDEX));

        assertThat(nameIndex.getIndexFields()).extracting(IndexField::getKey).containsExactly("firstName", "lastName");
        assertThat(nameIndex.getIndexFields()).extracting(IndexField::getDirection)
                .containsOnly(Sort.Direction.ASC);
        // No es unico: pueden existir dos trainers con el mismo nombre y apellido.
        assertThat(nameIndex.isUnique()).isFalse();
    }

    @Test
    @DisplayName("la busqueda por username usa el _id, que Mongo ya indexa de forma unica")
    void elUsernameEsElIdIndexado() {
        assertThat(indexes()).extracting(IndexInfo::getName).contains("_id_");
    }

    @Test
    @DisplayName("ejecutarlo otra vez no falla ni duplica los indices")
    void esIdempotente() {
        int before = indexes().size();

        initializer.ensureIndexes();
        initializer.ensureIndexes();

        assertThat(indexes()).hasSize(before);
    }
}
