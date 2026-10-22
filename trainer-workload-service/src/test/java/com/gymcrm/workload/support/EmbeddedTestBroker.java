package com.gymcrm.workload.support;

import org.apache.activemq.broker.BrokerPlugin;
import org.apache.activemq.broker.BrokerService;
import org.apache.activemq.broker.region.policy.IndividualDeadLetterStrategy;
import org.apache.activemq.broker.region.policy.PolicyEntry;
import org.apache.activemq.broker.region.policy.PolicyMap;
import org.apache.activemq.security.AuthenticationUser;
import org.apache.activemq.security.SimpleAuthenticationPlugin;

import java.util.List;

/**
 * Un broker ActiveMQ REAL dentro de la JVM del test: puerto libre, sin disco, con usuario y password, y con la MISMA
 * politica de mensajes muertos que el modulo message-broker (una cola {@code DLQ.<cola>} por cola). Asi los tests ven el
 * comportamiento real de reentrega: un mensaje que agota sus reintentos aparece en su DLQ.
 */
public final class EmbeddedTestBroker implements AutoCloseable {

    public static final String USERNAME = "gymcrm";
    public static final String PASSWORD = "test-only-broker-password";

    private final BrokerService broker;

    private EmbeddedTestBroker(BrokerService broker) {
        this.broker = broker;
    }

    public static EmbeddedTestBroker start() {
        try {
            BrokerService service = new BrokerService();
            service.setBrokerName("workload-test-broker-" + System.nanoTime());
            service.setPersistent(false);
            service.setUseJmx(false);
            service.setUseShutdownHook(false);
            service.addConnector("tcp://localhost:0");

            SimpleAuthenticationPlugin authentication = new SimpleAuthenticationPlugin();
            authentication.setAnonymousAccessAllowed(false);
            authentication.setUsers(List.of(new AuthenticationUser(USERNAME, PASSWORD, "gymcrm")));
            service.setPlugins(new BrokerPlugin[]{authentication});

            IndividualDeadLetterStrategy deadLetter = new IndividualDeadLetterStrategy();
            deadLetter.setQueuePrefix("DLQ.");
            deadLetter.setUseQueueForQueueMessages(true);
            deadLetter.setProcessExpired(false);
            PolicyEntry entry = new PolicyEntry();
            entry.setQueue(">");
            entry.setDeadLetterStrategy(deadLetter);
            PolicyMap policy = new PolicyMap();
            policy.setPolicyEntries(List.of(entry));
            service.setDestinationPolicy(policy);

            service.start();
            service.waitUntilStarted();
            return new EmbeddedTestBroker(service);
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo levantar el broker de prueba", e);
        }
    }

    /** Direccion real del broker (el puerto lo eligio el sistema operativo). */
    public String url() {
        try {
            return broker.getTransportConnectors().get(0).getConnectUri().toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void close() {
        try {
            broker.stop();
            broker.waitUntilStopped();
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo detener el broker de prueba", e);
        }
    }
}
