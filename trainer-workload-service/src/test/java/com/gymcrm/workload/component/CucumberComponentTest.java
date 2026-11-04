package com.gymcrm.workload.component;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectClasspathResource;
import org.junit.platform.suite.api.Suite;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;

/**
 * Punto de entrada de los tests de COMPONENTE de trainer-workload-service (Task_Testing, punto 1): lanza todos los
 * escenarios de {@code src/test/resources/features} con el motor de Cucumber, dentro de la fase {@code test} de Maven.
 *
 * <p>Un test de componente prueba UN servicio completo, como una caja negra, con sus colaboradores externos reemplazados
 * por piezas de prueba: aca se levanta el servicio real (Tomcat, Spring Security, consumidor JMS, Spring Data MongoDB) y
 * se le habla por sus dos puertas, HTTP (las consultas) y la cola de ActiveMQ (los avisos de gym-crm). Sus dos
 * dependencias, el broker y MongoDB, son servidores reales dentro de la JVM del test (ver {@link ComponentTestContext}).</p>
 *
 * <p>Seleccion desde la linea de comandos, por etiquetas (ver el README): por ejemplo
 * {@code mvn -pl trainer-workload-service test -Dcucumber.filter.tags="@consumer"} corre solo lo que pasa con los avisos
 * de la cola, y {@code -Dcucumber.filter.tags="@negative"} solo los casos de error.</p>
 */
@Suite
@IncludeEngines("cucumber")
@SelectClasspathResource("features")
// Los pasos propios del servicio y los que comparten los modulos de test: HTTP (status, cabeceras, JSON), log y mensajes muertos.
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "com.gymcrm.workload.component,com.gymcrm.testsupport.cucumber,"
        + "com.gymcrm.testsupport.logging,com.gymcrm.testsupport.queue")
public class CucumberComponentTest {
}
