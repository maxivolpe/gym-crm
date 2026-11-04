package com.gymcrm.testsupport.broker;

import com.gymcrm.testsupport.net.FreePort;
import org.apache.activemq.broker.BrokerFilter;
import org.apache.activemq.broker.BrokerPlugin;
import org.apache.activemq.broker.BrokerService;
import org.apache.activemq.broker.ProducerBrokerExchange;
import org.apache.activemq.broker.region.policy.IndividualDeadLetterStrategy;
import org.apache.activemq.broker.region.policy.PolicyEntry;
import org.apache.activemq.broker.region.policy.PolicyMap;
import org.apache.activemq.command.Message;
import org.apache.activemq.security.AuthenticationUser;
import org.apache.activemq.security.SimpleAuthenticationPlugin;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Un broker ActiveMQ REAL dentro de la JVM del test, configurado como el modulo {@code message-broker}: usuario y
 * password (sin acceso anonimo) y una cola de mensajes muertos {@code DLQ.<cola>} por cada cola. Sin mocks de JMS: lo que
 * se publica llega de verdad y lo que agota sus reintentos aparece de verdad en su DLQ.
 *
 * <p>Se puede <b>apagar y volver a encender en el MISMO puerto</b> ({@link #stop()} / {@link #restart()}): asi se prueba
 * que un servicio en marcha responde bien con el broker caido y se recupera solo cuando vuelve. Y puede simular un
 * broker lento ({@link #delaySends}): cada envio tarda eso antes de confirmarse, que es como se prueba el timeout de
 * confirmacion sin inventar un protocolo.</p>
 *
 * <p>No persiste: un broker que se reinicia vuelve con las colas vacias.</p>
 */
public final class EmbeddedTestBroker implements AutoCloseable {

    public static final String USERNAME = "gymcrm";
    public static final String PASSWORD = "test-only-broker-password";
    public static final String DEAD_LETTER_PREFIX = "DLQ.";

    private final int port;
    private final AtomicLong sendDelayMillis = new AtomicLong();
    private BrokerService broker;

    private EmbeddedTestBroker(int port) {
        this.port = port;
    }

    /** Levanta un broker en un puerto libre. */
    public static EmbeddedTestBroker start() {
        EmbeddedTestBroker embedded = new EmbeddedTestBroker(freePort());
        embedded.launch();
        return embedded;
    }

    /** Direccion del broker; no cambia aunque se apague y se vuelva a encender. */
    public String url() {
        return "tcp://localhost:" + port;
    }

    /** Apaga el broker (lo que ve un servicio cuando el broker se cae). Sin efecto si ya esta apagado. */
    public synchronized void stop() {
        if (broker == null) {
            return;
        }
        try {
            broker.stop();
            broker.waitUntilStopped();
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo detener el broker de prueba", e);
        } finally {
            broker = null;
        }
    }

    /** Lo vuelve a levantar en el mismo puerto, sin mensajes. Sin efecto si ya esta encendido. */
    public synchronized void restart() {
        if (broker == null) {
            launch();
        }
    }

    /** Hace que cada envio tarde {@code delay} antes de confirmarse. {@link Duration#ZERO} lo vuelve normal. */
    public void delaySends(Duration delay) {
        sendDelayMillis.set(delay.toMillis());
    }

    @Override
    public void close() {
        stop();
    }

    private synchronized void launch() {
        try {
            BrokerService service = new BrokerService();
            service.setBrokerName("test-broker-" + System.nanoTime());
            service.setPersistent(false);
            service.setUseJmx(false);
            service.setUseShutdownHook(false);
            service.addConnector(url());

            SimpleAuthenticationPlugin authentication = new SimpleAuthenticationPlugin();
            authentication.setAnonymousAccessAllowed(false);
            authentication.setUsers(List.of(new AuthenticationUser(USERNAME, PASSWORD, "gymcrm")));
            service.setPlugins(new BrokerPlugin[]{authentication, delayingPlugin()});
            service.setDestinationPolicy(deadLetterPolicy());

            service.start();
            service.waitUntilStarted();
            broker = service;
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo levantar el broker de prueba", e);
        }
    }

    /** Una DLQ por cola ({@code DLQ.<cola>}), igual que el message-broker de produccion. */
    private static PolicyMap deadLetterPolicy() {
        IndividualDeadLetterStrategy deadLetter = new IndividualDeadLetterStrategy();
        deadLetter.setQueuePrefix(DEAD_LETTER_PREFIX);
        deadLetter.setUseQueueForQueueMessages(true);
        deadLetter.setProcessExpired(false);
        PolicyEntry entry = new PolicyEntry();
        entry.setQueue(">");
        entry.setDeadLetterStrategy(deadLetter);
        PolicyMap policy = new PolicyMap();
        policy.setPolicyEntries(List.of(entry));
        return policy;
    }

    /** Plugin que espera antes de aceptar cada mensaje; mientras el retardo sea 0 no hace nada. */
    private BrokerPlugin delayingPlugin() {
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

    private static int freePort() {
        return FreePort.next();
    }
}
