package com.gymcrm.workload.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Configuracion propia de la conexion con MongoDB ({@code gymcrm.workload.mongo.*}). La URI de conexion no esta aca:
 * es la de Spring Boot ({@code spring.data.mongodb.uri}), que cada perfil define a su manera. (La propiedad hermana
 * {@code ensure-indexes} la lee {@link MongoIndexInitializer}.)
 *
 * @param serverSelectionTimeout cuanto espera el driver a encontrar un servidor disponible antes de rendirse. El valor
 *                               por defecto del driver (30 s) dejaria colgado cada request HTTP, y cada hilo que
 *                               consume la cola, durante medio minuto cuando la base cae. Con un valor corto la
 *                               operacion falla rapido (503 en la API, reintento con espera en la cola) y se
 *                               recupera sola cuando la base vuelve. Debe cubrir una eleccion de primario si hay un
 *                               replica set (unos segundos): por eso es mas largo en prod
 */
@ConfigurationProperties(prefix = "gymcrm.workload.mongo")
public record WorkloadMongoProperties(@DefaultValue("5s") Duration serverSelectionTimeout) {

    public WorkloadMongoProperties {
        if (serverSelectionTimeout == null || serverSelectionTimeout.isZero() || serverSelectionTimeout.isNegative()) {
            throw new IllegalArgumentException("gymcrm.workload.mongo.server-selection-timeout debe ser mayor que cero");
        }
    }
}
