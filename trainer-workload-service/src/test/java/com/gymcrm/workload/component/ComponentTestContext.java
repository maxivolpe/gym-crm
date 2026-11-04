package com.gymcrm.workload.component;

import com.gymcrm.testsupport.broker.EmbeddedTestBroker;
import com.gymcrm.workload.TrainerWorkloadApplication;
import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * El contexto de Spring que comparten TODOS los escenarios: el servicio REAL escuchando en un puerto aleatorio (se le habla
 * por HTTP, sin MockMvc) y consumiendo de verdad la cola de un broker ActiveMQ propio, y guardando en un MongoDB propio. Se
 * levanta una sola vez; los escenarios no se pisan porque cada uno usa sus propios trainers.
 *
 * <p>Los tiempos son cortos a proposito, para que lo que en produccion tarda segundos (un reintento, darse cuenta de que la
 * base cayo) se pueda probar sin esperar: 6 reintentos con espera de 0,2 s a 1 s, y 0,5 s para encontrar a Mongo.</p>
 */
@CucumberContextConfiguration
@SpringBootTest(
        classes = TrainerWorkloadApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                // En los tests de Spring la mensajeria y los indices arrancan apagados (no hay nada al lado): aca se encienden.
                "gymcrm.workload.messaging.enabled=true",
                "gymcrm.workload.messaging.consumers=3",
                "gymcrm.workload.messaging.redelivery.maximum-redeliveries=6",
                "gymcrm.workload.messaging.redelivery.initial-delay=200ms",
                "gymcrm.workload.messaging.redelivery.maximum-delay=1s",
                "gymcrm.workload.mongo.ensure-indexes=true",
                "gymcrm.workload.mongo.server-selection-timeout=500ms",
                // El health de Mongo (un ping a la base) es lo que pasa a DOWN cuando la base se cae.
                "management.health.mongo.enabled=true"})
@Import(ComponentTestBeans.class)
public class ComponentTestContext {

    @DynamicPropertySource
    static void servers(DynamicPropertyRegistry registry) {
        registry.add("spring.activemq.broker-url", ComponentTestBeans.BROKER::url);
        registry.add("spring.activemq.user", () -> EmbeddedTestBroker.USERNAME);
        registry.add("spring.activemq.password", () -> EmbeddedTestBroker.PASSWORD);
        registry.add("spring.data.mongodb.uri", () -> ComponentTestBeans.MONGO.uri("componenttests"));
    }
}
