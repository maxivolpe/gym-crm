package com.gymcrm.integration.workload;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.jms.ConnectionFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.jms.activemq.ActiveMQConnectionFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.jms.support.converter.MappingJackson2MessageConverter;
import org.springframework.jms.support.converter.MessageType;

import java.util.Map;

/**
 * Arma la mensajeria hacia trainer-workload-service (solo si la integracion esta habilitada). La conexion con
 * ActiveMQ ({@code spring.activemq.*}) la autoconfigura Spring Boot; aca se agrega lo propio del proyecto:
 * timeouts, el formato JSON de los mensajes y el {@link JmsTemplate} que los publica.
 */
@Configuration
@ConditionalOnProperty(prefix = "gymcrm.integration.workload", name = "enabled", havingValue = "true",
        matchIfMissing = true)
public class WorkloadMessagingConfig {

    /** Nombre de la propiedad JMS donde viaja el identificador logico del tipo de mensaje. */
    static final String TYPE_ID_PROPERTY = "_type";

    /**
     * Ajusta la fabrica de conexiones que crea Boot, para que NINGUNA espera al broker sea ilimitada: sin esto un broker
     * colgado colgaria cada request de gym-crm. Un solo valor ({@code send-timeout}) gobierna todo:
     * <ul>
     *   <li>la confirmacion del broker en cada envio persistente (sin limite por defecto);</li>
     *   <li>el tiempo para abrir la conexion TCP y para completar el saludo del protocolo (por defecto 10 s si el
     *       broker acepta la conexion pero no contesta). Esto se agrega a la URL cuando es {@code tcp://}; una URL
     *       {@code failover:} se ajusta en la propia URL (ver los application-*.properties).</li>
     * </ul>
     */
    @Bean
    public ActiveMQConnectionFactoryCustomizer workloadConnectionFactoryCustomizer(
            WorkloadMessagingProperties properties) {
        int timeoutMillis = Math.toIntExact(properties.sendTimeout().toMillis());
        return factory -> {
            factory.setSendTimeout(timeoutMillis);
            factory.setConnectResponseTimeout(timeoutMillis);
            factory.setBrokerURL(withConnectTimeouts(factory.getBrokerURL(), timeoutMillis));
        };
    }

    /**
     * Agrega a una URL {@code tcp://} los limites de conexion y de saludo si no los trae. Cualquier otra URL se deja
     * como esta: un {@code failover:(...)} anida las direcciones y sus opciones van adentro.
     */
    static String withConnectTimeouts(String brokerUrl, int timeoutMillis) {
        if (brokerUrl == null || !brokerUrl.startsWith("tcp://")) {
            return brokerUrl;
        }
        StringBuilder url = new StringBuilder(brokerUrl);
        String separator = brokerUrl.contains("?") ? "&" : "?";
        for (String option : new String[]{"connectionTimeout", "negotiateTimeout"}) {
            if (!brokerUrl.contains(option + "=")) {
                url.append(separator).append(option).append("=").append(timeoutMillis);
                separator = "&";
            }
        }
        return url.toString();
    }

    /**
     * Convierte el aviso a JSON de texto y viceversa, con el ObjectMapper de Spring Boot. El mensaje no lleva el
     * nombre de una clase Java sino un identificador logico ({@link WorkloadMessage#TYPE_ID}): como los servicios no
     * comparten clases, cada uno lo asocia a la suya.
     */
    @Bean
    public MappingJackson2MessageConverter workloadMessageConverter(ObjectMapper objectMapper) {
        MappingJackson2MessageConverter converter = new MappingJackson2MessageConverter();
        converter.setObjectMapper(objectMapper);
        converter.setTargetType(MessageType.TEXT);
        converter.setTypeIdPropertyName(TYPE_ID_PROPERTY);
        converter.setTypeIdMappings(Map.of(WorkloadMessage.TYPE_ID, WorkloadMessage.class));
        return converter;
    }

    /**
     * Plantilla de envio. Mensajes PERSISTENT (el broker los guarda en disco antes de confirmar) y sin sesion
     * transaccional de JMS: el envio es inmediato y sincronico, que es lo que necesita TrainerWorkloadNotifier para
     * saber, dentro de la transaccion de negocio, si el aviso quedo o no.
     */
    @Bean
    public JmsTemplate workloadJmsTemplate(ConnectionFactory connectionFactory,
                                           MappingJackson2MessageConverter workloadMessageConverter) {
        JmsTemplate template = new JmsTemplate(connectionFactory);
        template.setMessageConverter(workloadMessageConverter);
        template.setExplicitQosEnabled(true);
        template.setDeliveryPersistent(true);
        return template;
    }

    @Bean
    public TrainerWorkloadClient trainerWorkloadClient(JmsTemplate workloadJmsTemplate,
                                                      WorkloadMessagingProperties properties) {
        return new JmsTrainerWorkloadClient(workloadJmsTemplate, properties.queue());
    }
}
