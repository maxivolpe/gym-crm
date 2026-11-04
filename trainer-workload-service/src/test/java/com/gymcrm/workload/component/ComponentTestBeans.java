package com.gymcrm.workload.component;

import com.gymcrm.testsupport.broker.EmbeddedTestBroker;
import com.gymcrm.testsupport.logging.LogCapture;
import com.gymcrm.testsupport.mongo.EmbeddedTestMongo;
import com.gymcrm.testsupport.queue.QueueProbe;
import com.gymcrm.workload.component.support.ScenarioWorld;
import com.gymcrm.workload.security.ServiceJwtProperties;
import com.gymcrm.workload.support.TestTokens;
import io.cucumber.spring.ScenarioScope;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Piezas de prueba que se suman al contexto real del servicio. Se declaran aca (y no con {@code @Component}) para que el
 * escaneo de la aplicacion no las encuentre en ningun otro test: {@code @TestConfiguration} queda fuera del escaneo.
 */
@TestConfiguration(proxyBeanMethods = false)
class ComponentTestBeans {

    /** Un broker y un MongoDB para toda la JVM: arrancarlos por escenario seria lento. Se apagan solos al terminar la JVM. */
    static final EmbeddedTestBroker BROKER = startSharedBroker();
    static final EmbeddedTestMongo MONGO = startSharedMongo();

    private static EmbeddedTestBroker startSharedBroker() {
        EmbeddedTestBroker broker = EmbeddedTestBroker.start();
        Runtime.getRuntime().addShutdownHook(new Thread(broker::close, "component-test-broker-shutdown"));
        return broker;
    }

    private static EmbeddedTestMongo startSharedMongo() {
        EmbeddedTestMongo mongo = EmbeddedTestMongo.start();
        Runtime.getRuntime().addShutdownHook(new Thread(mongo::close, "component-test-mongo-shutdown"));
        return mongo;
    }

    // destroyMethod vacio: los cierra el hook de la JVM, no el contexto (que se cierra antes que el ultimo escenario).
    @Bean(destroyMethod = "")
    EmbeddedTestBroker embeddedBroker() {
        return BROKER;
    }

    @Bean(destroyMethod = "")
    EmbeddedTestMongo embeddedMongo() {
        return MONGO;
    }

    /** Lo que gym-crm publica para este servicio, visto desde el otro lado de la cola: el test publica y lee la DLQ. */
    @Bean(destroyMethod = "close")
    QueueProbe queueProbe(EmbeddedTestBroker broker) {
        return new QueueProbe(broker.url(), EmbeddedTestBroker.USERNAME, EmbeddedTestBroker.PASSWORD);
    }

    /** Fabrica los tokens de servicio, validos y rotos, con el secreto de los tests. */
    @Bean
    TestTokens testTokens(ServiceJwtProperties properties) {
        return TestTokens.from(properties);
    }

    /** Lo que el servicio escribe en su log durante UN escenario: la captura empieza y termina con cada uno. */
    @Bean
    @ScenarioScope
    LogCapture logCapture() {
        return new LogCapture();
    }

    /** El estado de UN escenario: se crea de nuevo para cada uno, asi ninguno hereda datos del anterior (FIRST). */
    @Bean
    @ScenarioScope
    ScenarioWorld scenarioWorld(@Value("${local.server.port}") int port, QueueProbe queue, TestTokens tokens) {
        return new ScenarioWorld(port, queue, tokens);
    }
}
