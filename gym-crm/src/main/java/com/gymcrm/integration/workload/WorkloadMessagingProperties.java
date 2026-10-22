package com.gymcrm.integration.workload;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Configuracion de la mensajeria hacia trainer-workload-service ({@code gymcrm.integration.workload.*}). La
 * direccion y las credenciales del broker no estan aca: son las de Spring Boot ({@code spring.activemq.*}),
 * que cada perfil define a su manera.
 *
 * @param queue       cola donde se publican los avisos; el consumidor lee de la misma
 * @param sendTimeout cuanto esperar al broker, tanto para que conteste al conectarse como para que confirme que
 *                    guardo el aviso. Si vence al confirmar, NO se sabe si el aviso quedo en la cola
 */
@ConfigurationProperties(prefix = "gymcrm.integration.workload")
public record WorkloadMessagingProperties(
        @DefaultValue("trainer-workload.updates") String queue,
        @DefaultValue("3s") Duration sendTimeout) {

    public WorkloadMessagingProperties {
        if (queue == null || queue.isBlank()) {
            throw new IllegalArgumentException("gymcrm.integration.workload.queue no puede estar vacio");
        }
        if (sendTimeout == null || sendTimeout.isZero() || sendTimeout.isNegative()) {
            // Con 0 el cliente de ActiveMQ espera sin limite: un broker colgado colgaria cada request.
            throw new IllegalArgumentException("gymcrm.integration.workload.send-timeout debe ser mayor que cero");
        }
    }
}
