package com.gymcrm.workload.config;

import jakarta.validation.Validator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.mongo.MongoClientSettingsBuilderCustomizer;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.core.convert.DefaultMongoTypeMapper;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.mapping.event.ValidatingMongoEventListener;

import java.util.concurrent.TimeUnit;

/**
 * Configuracion de MongoDB que Boot no trae de fabrica.
 *
 * <p>Mongo no tiene esquema ni restricciones como una base relacional: acepta cualquier documento. La validacion
 * vive entonces en la aplicacion, y {@link ValidatingMongoEventListener} la aplica en el unico lugar por el que pasan
 * todas las escrituras: justo antes de guardar, valida el documento con las anotaciones de Bean Validation que tiene
 * ({@code @NotBlank}, {@code @Min}...). Un documento invalido no llega a la base.</p>
 */
@Configuration
@EnableConfigurationProperties(WorkloadMongoProperties.class)
public class MongoConfig {

    @Bean
    public ValidatingMongoEventListener validatingMongoEventListener(Validator validator) {
        return new ValidatingMongoEventListener(validator);
    }

    /**
     * Cuanto espera el driver a encontrar un servidor antes de fallar (ver {@link WorkloadMongoProperties}). Se aplica
     * despues de leer la URI, asi que manda por sobre un serverSelectionTimeoutMS que traiga la URI.
     *
     * <p>Es {@code static} a proposito: el cliente de Mongo necesita este customizer para crearse, y esta clase pide el
     * conversor (que necesita al cliente) en {@link #withoutClassField}. Un metodo {@code @Bean} estatico no necesita
     * instanciar la clase, y asi se evita el ciclo.</p>
     */
    @Bean
    public static MongoClientSettingsBuilderCustomizer workloadMongoClientCustomizer(
            WorkloadMongoProperties properties) {
        return settings -> settings.applyToClusterSettings(cluster -> cluster.serverSelectionTimeout(
                properties.serverSelectionTimeout().toMillis(), TimeUnit.MILLISECONDS));
    }

    /**
     * Spring Data agrega por defecto un campo {@code _class} con el nombre de la clase Java a cada documento, para
     * poder leer jerarquias. Aca no hay ninguna (siempre se lee un {@code TrainerTrainingSummary}), asi que sobra:
     * sin el, el documento guardado tiene exactamente la estructura del enunciado y no queda atado al nombre de un
     * paquete (renombrar la clase no deja la coleccion ilegible).
     */
    @Autowired
    void withoutClassField(MappingMongoConverter converter) {
        converter.setTypeMapper(new DefaultMongoTypeMapper(null));
    }
}
