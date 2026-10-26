package com.gymcrm.workload.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gymcrm.workload.dto.WorkloadUpdateRequest;
import com.gymcrm.workload.service.TrainerTrainingSummaryService;
import jakarta.jms.ConnectionFactory;
import jakarta.validation.Validator;
import org.apache.activemq.RedeliveryPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.jms.DefaultJmsListenerContainerFactoryConfigurer;
import org.springframework.boot.autoconfigure.jms.activemq.ActiveMQConnectionFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jms.config.DefaultJmsListenerContainerFactory;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.jms.support.converter.MappingJackson2MessageConverter;
import org.springframework.jms.support.converter.MessageType;

import java.util.Map;

/**
 * Arma el consumo de la cola (solo si {@code gymcrm.workload.messaging.enabled}, que es lo normal). La conexion con
 * ActiveMQ ({@code spring.activemq.*}) la autoconfigura Spring Boot; aca se agrega lo propio del servicio: el formato
 * JSON, la politica de reintentos, el contenedor con sus consumidores y la publicacion en la DLQ.
 */
@Configuration
@ConditionalOnProperty(prefix = "gymcrm.workload.messaging", name = "enabled", havingValue = "true",
        matchIfMissing = true)
public class WorkloadMessagingConfig {

    static final String LISTENER_FACTORY = "workloadListenerContainerFactory";

    /** Nombre de la propiedad JMS donde viaja el identificador logico del tipo de mensaje (el mismo que usa gym-crm). */
    static final String TYPE_ID_PROPERTY = "_type";
    /** Identificador logico del aviso de workload, asociado ACA a nuestra propia clase: no se comparten clases con gym-crm. */
    static final String WORKLOAD_TYPE_ID = "workloadUpdate";

    private static final Logger log = LoggerFactory.getLogger(WorkloadMessagingConfig.class);

    /**
     * Politica de reentrega del cliente de ActiveMQ: ante un fallo pasajero, el mensaje se reintenta con espera
     * creciente (0,5 s, 1 s, 2 s... hasta el tope) y, agotados los reintentos, el broker lo manda a la DLQ. Tambien
     * fija el prefetch de las colas.
     */
    @Bean
    public ActiveMQConnectionFactoryCustomizer workloadConnectionFactoryCustomizer(
            WorkloadMessagingProperties properties) {
        WorkloadMessagingProperties.Redelivery redelivery = properties.redelivery();
        return factory -> {
            RedeliveryPolicy policy = factory.getRedeliveryPolicy();
            policy.setMaximumRedeliveries(redelivery.maximumRedeliveries());
            policy.setInitialRedeliveryDelay(redelivery.initialDelay().toMillis());
            policy.setRedeliveryDelay(redelivery.initialDelay().toMillis());
            policy.setUseExponentialBackOff(true);
            policy.setBackOffMultiplier(redelivery.backOffMultiplier());
            policy.setMaximumRedeliveryDelay(redelivery.maximumDelay().toMillis());
            factory.getPrefetchPolicy().setQueuePrefetch(properties.prefetch());
        };
    }

    /** Lee el JSON con el ObjectMapper de Spring Boot y valida cada aviso con las reglas del DTO. */
    @Bean
    public WorkloadMessageConverter workloadMessageConverter(ObjectMapper objectMapper, Validator validator) {
        MappingJackson2MessageConverter json = new MappingJackson2MessageConverter(objectMapper);
        json.setTargetType(MessageType.TEXT);
        json.setTypeIdPropertyName(TYPE_ID_PROPERTY);
        json.setTypeIdMappings(Map.of(WORKLOAD_TYPE_ID, WorkloadUpdateRequest.class));
        return new WorkloadMessageConverter(json, validator);
    }

    /**
     * El contenedor que consume la cola. {@code consumers} hilos por instancia (cantidad fija: si el broker reparte
     * por grupos, que un consumidor aparezca o desaparezca a mitad de camino reordenaria avisos del mismo trainer) y
     * sesion transaccional: el mensaje solo se confirma si el listener termina bien; si lanza, se reentrega.
     */
    @Bean(name = LISTENER_FACTORY)
    public DefaultJmsListenerContainerFactory workloadListenerContainerFactory(
            DefaultJmsListenerContainerFactoryConfigurer configurer, ConnectionFactory connectionFactory,
            WorkloadMessageConverter workloadMessageConverter, WorkloadMessagingProperties properties) {
        DefaultJmsListenerContainerFactory factory = new DefaultJmsListenerContainerFactory();
        configurer.configure(factory, connectionFactory);
        factory.setMessageConverter(workloadMessageConverter);
        factory.setSessionTransacted(true);
        // "n-n" y no "n": un numero solo significa "hasta n, arrancando con 1" (el contenedor sube y baja consumidores segun la
        // carga), y eso es justo lo que se evita aca.
        factory.setConcurrency(properties.consumers() + "-" + properties.consumers());
        // Sin esto el contenedor loguea cada fallo con su stack trace completo en cada reintento.
        factory.setErrorHandler(WorkloadMessagingConfig::logProcessingFailure);
        return factory;
    }

    /**
     * Una linea por intento fallido. Solo el TIPO de la causa de fondo, nunca el mensaje de la excepcion: el de una
     * excepcion de la base de datos puede traer fragmentos de las filas (por ejemplo, el username de un trainer en una
     * violacion de clave unica). El detalle completo queda a nivel DEBUG.
     */
    static void logProcessingFailure(Throwable failure) {
        Throwable root = failure;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        log.warn("No se pudo procesar un aviso; el broker lo reentregara segun la politica de reintentos ({})",
                root.getClass().getSimpleName());
        log.debug("Detalle del fallo al procesar un aviso", failure);
    }

    /**
     * Plantilla para publicar en la DLQ. Con su conversor por defecto, un String sale como mensaje de texto sin tocar
     * su contenido; los mensajes son persistentes, como los originales.
     */
    @Bean
    public DeadLetterPublisher deadLetterPublisher(ConnectionFactory connectionFactory,
                                                   WorkloadMessagingProperties properties) {
        JmsTemplate template = new JmsTemplate(connectionFactory);
        template.setExplicitQosEnabled(true);
        template.setDeliveryPersistent(true);
        return new DeadLetterPublisher(template, properties.deadLetterQueue(), properties.queue());
    }

    @Bean
    public WorkloadMessageListener workloadMessageListener(TrainerTrainingSummaryService service,
                                                           DeadLetterPublisher deadLetterPublisher) {
        return new WorkloadMessageListener(service, deadLetterPublisher);
    }
}
