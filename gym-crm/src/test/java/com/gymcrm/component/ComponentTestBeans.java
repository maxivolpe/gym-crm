package com.gymcrm.component;

import com.gymcrm.component.support.ScenarioWorld;
import com.gymcrm.support.MutableClock;
import com.gymcrm.testsupport.broker.EmbeddedTestBroker;
import com.gymcrm.testsupport.logging.LogCapture;
import com.gymcrm.testsupport.queue.QueueProbe;
import io.cucumber.spring.ScenarioScope;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.time.Instant;

/**
 * Piezas de prueba que se suman al contexto real de gym-crm. Se declaran aca (y no con {@code @Component}) para que el
 * escaneo de la aplicacion no las encuentre en ningun otro test: {@code @TestConfiguration} queda fuera del escaneo.
 */
@TestConfiguration(proxyBeanMethods = false)
class ComponentTestBeans {

    /** Un broker ActiveMQ para toda la JVM: arrancarlo por escenario seria lento. Se apaga solo al terminar la JVM. */
    static final EmbeddedTestBroker BROKER = startSharedBroker();

    private static EmbeddedTestBroker startSharedBroker() {
        EmbeddedTestBroker broker = EmbeddedTestBroker.start();
        Runtime.getRuntime().addShutdownHook(new Thread(broker::close, "component-test-broker-shutdown"));
        return broker;
    }

    @Bean(destroyMethod = "")
    EmbeddedTestBroker embeddedBroker() {
        return BROKER;
    }

    /** Lo que gym-crm publico para el microservicio de horas, visto desde el otro lado de la cola. */
    @Bean(destroyMethod = "close")
    QueueProbe queueProbe(EmbeddedTestBroker broker) {
        return new QueueProbe(broker.url(), EmbeddedTestBroker.USERNAME, EmbeddedTestBroker.PASSWORD);
    }

    /**
     * Un reloj que el test mueve a mano: el bloqueo de 5 minutos y la expiracion del JWT se prueban sin dormir. Lo
     * usan los mismos beans que en produccion (login, JWT y tokens revocados).
     */
    @Bean
    @Primary
    MutableClock controllableClock() {
        return new MutableClock(Instant.now());
    }

    /** Lo que gym-crm escribe en su log durante UN escenario: la captura empieza y termina con cada uno. */
    @Bean
    @ScenarioScope
    LogCapture logCapture() {
        return new LogCapture();
    }

    /** El estado de UN escenario: se crea de nuevo para cada uno, asi ninguno hereda datos del anterior (FIRST). */
    @Bean
    @ScenarioScope
    ScenarioWorld scenarioWorld(@Value("${local.server.port}") int port, MutableClock clock, QueueProbe queue) {
        return new ScenarioWorld(port, clock, queue);
    }
}
