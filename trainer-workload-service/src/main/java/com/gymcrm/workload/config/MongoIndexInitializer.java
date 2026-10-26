package com.gymcrm.workload.config;

import com.gymcrm.workload.domain.TrainerTrainingSummary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexDefinition;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.index.IndexResolver;
import org.springframework.data.mongodb.core.index.MongoPersistentEntityIndexResolver;
import org.springframework.stereotype.Component;

/**
 * Crea al arrancar los indices de la coleccion de resumenes, a partir de las anotaciones del documento
 * ({@link TrainerTrainingSummary}: el compuesto {@code (firstName, lastName)} de la Note 1 del enunciado). El indice
 * por username no hace falta: es el {@code _id}, y Mongo ya lo indexa de forma unica.
 *
 * <p>Se hace explicito, y no con {@code spring.data.mongodb.auto-index-creation}, para que quede a la vista y sea
 * verificable: si no se pueden crear, el servicio no arranca (corre como un {@link ApplicationRunner}, antes de
 * atender trafico) en vez de funcionar sin el indice y responder lento en silencio. Es idempotente: si el indice ya
 * existe con la misma definicion, no hace nada.</p>
 *
 * <p>Se puede apagar con {@code gymcrm.workload.mongo.ensure-indexes=false}.</p>
 */
@Component
@ConditionalOnProperty(name = "gymcrm.workload.mongo.ensure-indexes", havingValue = "true", matchIfMissing = true)
public class MongoIndexInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(MongoIndexInitializer.class);

    private final MongoTemplate mongoTemplate;

    public MongoIndexInitializer(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        ensureIndexes();
    }

    void ensureIndexes() {
        IndexOperations indexOperations = mongoTemplate.indexOps(TrainerTrainingSummary.class);
        IndexResolver resolver = new MongoPersistentEntityIndexResolver(
                mongoTemplate.getConverter().getMappingContext());
        // Solo el nombre de la base: la URI puede traer usuario y password y nunca se loguea.
        log.info("Verificando los indices de la coleccion {} (base {})", TrainerTrainingSummary.COLLECTION,
                mongoTemplate.getDb().getName());
        for (IndexDefinition definition : resolver.resolveIndexFor(TrainerTrainingSummary.class)) {
            String name = indexOperations.ensureIndex(definition);
            log.info("Indice listo: {} en {}", name, TrainerTrainingSummary.COLLECTION);
        }
    }
}
