package com.gymcrm.broker;

import org.apache.activemq.broker.BrokerService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Mantiene vivo el proceso mientras el broker corre. Sin servidor web, ningun hilo de Spring evita que la JVM termine
 * apenas termina el arranque, y el broker se caeria al instante; por eso se deja un hilo NO daemon esperando hasta que el
 * broker se detiene (Ctrl+C o cierre ordenado del contexto).
 *
 * <p>Es un hilo aparte y no un bloqueo dentro del runner a proposito: un {@link ApplicationRunner} que no vuelve
 * impide que Spring Boot publique el evento de aplicacion lista ({@code ApplicationReadyEvent}) y marque la aplicacion
 * como disponible.</p>
 *
 * <p>Se apaga con {@code gymcrm.broker.keep-alive=false}, para los tests, que no necesitan mantener la JVM viva.</p>
 */
@Component
@ConditionalOnProperty(prefix = "gymcrm.broker", name = "keep-alive", havingValue = "true", matchIfMissing = true)
public class BrokerKeepAlive implements ApplicationRunner {

    private final BrokerService broker;

    public BrokerKeepAlive(BrokerService broker) {
        this.broker = broker;
    }

    @Override
    public void run(ApplicationArguments args) {
        Thread keepAlive = new Thread(broker::waitUntilStopped, "broker-keep-alive");
        keepAlive.setDaemon(false);
        keepAlive.start();
    }
}
