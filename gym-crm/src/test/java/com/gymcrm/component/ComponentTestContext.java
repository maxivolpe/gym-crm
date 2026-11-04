package com.gymcrm.component;

import com.gymcrm.GymCrmApplication;
import com.gymcrm.testsupport.broker.EmbeddedTestBroker;
import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * El contexto de Spring que comparten TODOS los escenarios: la aplicacion REAL de gym-crm escuchando en un puerto
 * aleatorio (se le habla por HTTP, sin MockMvc), con su base H2 propia y su mensajeria encendida contra el broker de
 * prueba. Se levanta una sola vez; los escenarios no se pisan porque cada uno crea sus propios usuarios.
 */
@CucumberContextConfiguration
// Por defecto los tests de Boot no crean los registros de metricas (y /actuator/prometheus ni existe); en produccion si.
@AutoConfigureObservability(tracing = false)
@SpringBootTest(
        classes = GymCrmApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:componenttests;DB_CLOSE_DELAY=-1",
                // La mensajeria arranca apagada en los tests de Spring (no hay broker); aca se enciende contra el de prueba.
                "gymcrm.integration.workload.enabled=true",
                "gymcrm.integration.workload.send-timeout=2s"})
@Import(ComponentTestBeans.class)
public class ComponentTestContext {

    @DynamicPropertySource
    static void broker(DynamicPropertyRegistry registry) {
        registry.add("spring.activemq.broker-url", ComponentTestBeans.BROKER::url);
        registry.add("spring.activemq.user", () -> EmbeddedTestBroker.USERNAME);
        registry.add("spring.activemq.password", () -> EmbeddedTestBroker.PASSWORD);
    }
}
