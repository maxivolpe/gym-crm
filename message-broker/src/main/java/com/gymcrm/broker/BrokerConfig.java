package com.gymcrm.broker;

import org.apache.activemq.broker.BrokerPlugin;
import org.apache.activemq.broker.BrokerService;
import org.apache.activemq.broker.region.policy.IndividualDeadLetterStrategy;
import org.apache.activemq.broker.region.policy.PolicyEntry;
import org.apache.activemq.broker.region.policy.PolicyMap;
import org.apache.activemq.command.ActiveMQDestination;
import org.apache.activemq.command.ActiveMQQueue;
import org.apache.activemq.security.AuthenticationUser;
import org.apache.activemq.security.SimpleAuthenticationPlugin;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.stream.Stream;

/**
 * Arma el broker ActiveMQ como un bean de Spring: Spring lo arranca con el contexto y lo detiene (de forma
 * ordenada) al cerrarse, sin hooks propios.
 *
 * <p>Lo que se configura, y por que:</p>
 * <ul>
 *   <li><b>Autenticacion obligatoria</b>: nadie se conecta sin usuario y password (sin acceso anonimo).</li>
 *   <li><b>Persistencia en disco</b> (KahaDB): un aviso ya aceptado por el broker no se pierde si este se reinicia.</li>
 *   <li><b>Una cola de mensajes muertos por cola</b> ({@code DLQ.<cola>}): un mensaje que el consumidor no logra
 *       procesar tras sus reintentos no se pierde ni traba la cola principal; queda en su DLQ para inspeccionarlo.
 *       Con la DLQ unica por defecto de ActiveMQ se mezclarian los mensajes de todas las colas.</li>
 *   <li><b>Colas creadas al arrancar</b>: existen (y se ven) aunque todavia no se haya conectado nadie.</li>
 * </ul>
 */
@Configuration
@EnableConfigurationProperties(BrokerProperties.class)
public class BrokerConfig {

    private static final Logger log = LoggerFactory.getLogger(BrokerConfig.class);

    /** Grupo (rol) de los usuarios de la aplicacion, para la autenticacion simple. */
    private static final String APPLICATION_GROUP = "gymcrm";

    @Bean(initMethod = "start", destroyMethod = "stop")
    public BrokerService brokerService(BrokerProperties properties) throws Exception {
        BrokerService broker = new BrokerService();
        broker.setBrokerName(properties.name());
        // Sin JMX (no se expone ninguna consola de administracion) y sin hook propio: el cierre lo maneja Spring.
        broker.setUseJmx(false);
        broker.setUseShutdownHook(false);
        broker.setPersistent(properties.persistent());
        if (properties.persistent()) {
            broker.setDataDirectory(properties.dataDirectory());
        }
        broker.addConnector(properties.connectorUri());
        broker.setPlugins(new BrokerPlugin[]{authentication(properties)});
        broker.setDestinationPolicy(deadLetterPolicy());
        broker.setDestinations(queuesToCreate(properties.queues()));
        log.info("Broker '{}' configurado: escucha en {}:{}, persistente={}, colas={}", properties.name(),
                properties.host(), properties.port(), properties.persistent(), properties.queues());
        return broker;
    }

    /** Solo el usuario de la aplicacion; el acceso anonimo esta apagado. */
    static BrokerPlugin authentication(BrokerProperties properties) {
        SimpleAuthenticationPlugin plugin = new SimpleAuthenticationPlugin();
        plugin.setAnonymousAccessAllowed(false);
        plugin.setUsers(List.of(new AuthenticationUser(properties.username(), properties.password(),
                APPLICATION_GROUP)));
        return plugin;
    }

    /**
     * Para toda cola ({@code >} = cualquier nombre), los mensajes que se declaran muertos van a {@code DLQ.<cola>}.
     * Se descartan los vencidos (un aviso que expiro no es un mensaje "envenenado") y los no persistentes.
     */
    static PolicyMap deadLetterPolicy() {
        IndividualDeadLetterStrategy deadLetter = new IndividualDeadLetterStrategy();
        deadLetter.setQueuePrefix(BrokerProperties.DEAD_LETTER_PREFIX);
        deadLetter.setUseQueueForQueueMessages(true);
        deadLetter.setProcessExpired(false);
        deadLetter.setProcessNonPersistent(false);

        PolicyEntry entry = new PolicyEntry();
        entry.setQueue(">");
        entry.setDeadLetterStrategy(deadLetter);

        PolicyMap policy = new PolicyMap();
        policy.setPolicyEntries(List.of(entry));
        return policy;
    }

    /** Cada cola configurada y su DLQ. */
    static ActiveMQDestination[] queuesToCreate(List<String> queues) {
        return queues.stream()
                .flatMap(queue -> Stream.of(queue, BrokerProperties.deadLetterQueue(queue)))
                .map(ActiveMQQueue::new)
                .toArray(ActiveMQDestination[]::new);
    }
}
