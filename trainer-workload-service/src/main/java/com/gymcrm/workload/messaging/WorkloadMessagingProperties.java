package com.gymcrm.workload.messaging;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Configuracion del consumo de avisos ({@code gymcrm.workload.messaging.*}). La direccion y las credenciales del
 * broker no estan aca: son las de Spring Boot ({@code spring.activemq.*}), que cada perfil define a su manera.
 *
 * @param queue           cola de la que se leen los avisos (la misma en la que publica gym-crm)
 * @param deadLetterQueue cola de mensajes muertos: recibe los mensajes invalidos y los que agotaron sus reintentos.
 *                        Por defecto es la {@code DLQ.<cola>} que el broker ya usa para estos ultimos
 * @param consumers       consumidores simultaneos DE ESTA INSTANCIA. Para escalar mas, se levantan mas instancias del
 *                        servicio: todas leen de la misma cola y el broker reparte los mensajes
 * @param prefetch        cuantos mensajes recibe cada consumidor por adelantado. Un valor bajo reparte mejor el
 *                        trabajo entre instancias (con uno alto, la primera en conectarse se queda con casi todo)
 * @param redelivery      que hacer cuando procesar un mensaje falla por un problema pasajero (p. ej. la base)
 */
@ConfigurationProperties(prefix = "gymcrm.workload.messaging")
public record WorkloadMessagingProperties(
        @DefaultValue("trainer-workload.updates") String queue,
        @DefaultValue("DLQ.trainer-workload.updates") String deadLetterQueue,
        @DefaultValue("2") int consumers,
        @DefaultValue("5") int prefetch,
        @DefaultValue Redelivery redelivery) {

    /**
     * @param maximumRedeliveries reintentos tras el primer intento; agotados, el broker manda el mensaje a la DLQ
     * @param initialDelay        espera antes del primer reintento
     * @param backOffMultiplier   cuanto crece la espera en cada reintento (2 = se duplica)
     * @param maximumDelay        tope de la espera entre reintentos
     */
    public record Redelivery(
            @DefaultValue("3") int maximumRedeliveries,
            @DefaultValue("500ms") Duration initialDelay,
            @DefaultValue("2") double backOffMultiplier,
            @DefaultValue("10s") Duration maximumDelay) {

        public Redelivery {
            if (maximumRedeliveries < 0) {
                throw new IllegalArgumentException("gymcrm.workload.messaging.redelivery.maximum-redeliveries no puede ser negativo");
            }
            if (initialDelay == null || initialDelay.isNegative()) {
                throw new IllegalArgumentException("gymcrm.workload.messaging.redelivery.initial-delay no puede ser negativo");
            }
            if (backOffMultiplier < 1) {
                throw new IllegalArgumentException("gymcrm.workload.messaging.redelivery.back-off-multiplier debe ser al menos 1");
            }
            if (maximumDelay == null || maximumDelay.compareTo(initialDelay) < 0) {
                throw new IllegalArgumentException("gymcrm.workload.messaging.redelivery.maximum-delay no puede ser menor que initial-delay");
            }
        }
    }

    public WorkloadMessagingProperties {
        if (queue == null || queue.isBlank()) {
            throw new IllegalArgumentException("gymcrm.workload.messaging.queue no puede estar vacio");
        }
        if (deadLetterQueue == null || deadLetterQueue.isBlank()) {
            throw new IllegalArgumentException("gymcrm.workload.messaging.dead-letter-queue no puede estar vacio");
        }
        if (queue.equals(deadLetterQueue)) {
            // Un mensaje invalido volveria a la misma cola y se leeria otra vez, para siempre.
            throw new IllegalArgumentException("La cola de mensajes muertos no puede ser la misma que la de avisos");
        }
        if (consumers < 1) {
            throw new IllegalArgumentException("gymcrm.workload.messaging.consumers debe ser al menos 1");
        }
        if (prefetch < 1) {
            throw new IllegalArgumentException("gymcrm.workload.messaging.prefetch debe ser al menos 1");
        }
    }
}
