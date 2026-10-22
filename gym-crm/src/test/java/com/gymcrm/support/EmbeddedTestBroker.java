package com.gymcrm.support;

import org.apache.activemq.broker.BrokerFilter;
import org.apache.activemq.broker.BrokerPlugin;
import org.apache.activemq.broker.BrokerService;
import org.apache.activemq.broker.ProducerBrokerExchange;
import org.apache.activemq.command.Message;
import org.apache.activemq.security.AuthenticationUser;
import org.apache.activemq.security.SimpleAuthenticationPlugin;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Un broker ActiveMQ REAL dentro de la JVM del test: puerto libre, sin disco y con usuario y password, como el de
 * produccion. Los tests de la integracion publican de verdad y leen lo que llego a la cola, sin mocks de JMS.
 *
 * <p>Puede simular un broker lento ({@link #delaySends}): cada envio tarda eso antes de confirmarse, que es como se
 * prueba el timeout de confirmacion sin inventar un protocolo.</p>
 */
public final class EmbeddedTestBroker implements AutoCloseable {

    public static final String USERNAME = "gymcrm";
    public static final String PASSWORD = "test-only-broker-password";

    private final BrokerService broker;
    private final AtomicLong sendDelayMillis;

    private EmbeddedTestBroker(BrokerService broker, AtomicLong sendDelayMillis) {
        this.broker = broker;
        this.sendDelayMillis = sendDelayMillis;
    }

    public static EmbeddedTestBroker start() {
        try {
            AtomicLong sendDelayMillis = new AtomicLong();
            BrokerService service = new BrokerService();
            service.setBrokerName("test-broker-" + System.nanoTime());
            service.setPersistent(false);
            service.setUseJmx(false);
            service.setUseShutdownHook(false);
            service.addConnector("tcp://localhost:0");

            SimpleAuthenticationPlugin authentication = new SimpleAuthenticationPlugin();
            authentication.setAnonymousAccessAllowed(false);
            authentication.setUsers(List.of(new AuthenticationUser(USERNAME, PASSWORD, "gymcrm")));
            service.setPlugins(new BrokerPlugin[]{authentication, delayingPlugin(sendDelayMillis)});

            service.start();
            service.waitUntilStarted();
            return new EmbeddedTestBroker(service, sendDelayMillis);
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo levantar el broker de prueba", e);
        }
    }

    /** Plugin que espera antes de aceptar cada mensaje; mientras el retardo sea 0 no hace nada. */
    private static BrokerPlugin delayingPlugin(AtomicLong sendDelayMillis) {
        return next -> new BrokerFilter(next) {
            @Override
            public void send(ProducerBrokerExchange exchange, Message message) throws Exception {
                long delay = sendDelayMillis.get();
                if (delay > 0) {
                    Thread.sleep(delay);
                }
                super.send(exchange, message);
            }
        };
    }

    /** Direccion real del broker (el puerto lo eligio el sistema operativo). */
    public String url() {
        try {
            return broker.getTransportConnectors().get(0).getConnectUri().toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Hace que cada envio tarde {@code delay} antes de confirmarse. {@link Duration#ZERO} lo vuelve normal. */
    public void delaySends(Duration delay) {
        sendDelayMillis.set(delay.toMillis());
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
