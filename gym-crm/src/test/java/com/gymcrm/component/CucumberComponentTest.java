package com.gymcrm.component;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectClasspathResource;
import org.junit.platform.suite.api.Suite;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;

/**
 * Punto de entrada de los tests de COMPONENTE de gym-crm (Task_Testing, punto 1): lanza todos los escenarios de
 * {@code src/test/resources/features} con el motor de Cucumber, dentro de la fase {@code test} de Maven.
 *
 * <p>Un test de componente prueba UN servicio completo, como una caja negra, con sus colaboradores externos reemplazados
 * por piezas de prueba: aca se levanta la aplicacion real (Tomcat, Spring Security, JPA sobre H2) y se le habla por HTTP,
 * y el unico vecino de gym-crm, trainer-workload-service, se reemplaza por un broker ActiveMQ en la JVM cuya cola
 * lee el test (ver {@link ComponentTestContext}).</p>
 *
 * <p>Seleccion desde la linea de comandos, por etiquetas (ver el README): por ejemplo
 * {@code mvn -pl gym-crm test -Dcucumber.filter.tags="@login"} corre solo los escenarios del login, y
 * {@code -Dcucumber.filter.tags="@negative"} solo los casos de error.</p>
 */
@Suite
@IncludeEngines("cucumber")
@SelectClasspathResource("features")
// Los pasos propios de gym-crm, los genericos de HTTP (status, cabeceras, JSON) y los de log que comparten los modulos de test.
@ConfigurationParameter(key = GLUE_PROPERTY_NAME,
        value = "com.gymcrm.component,com.gymcrm.testsupport.cucumber,com.gymcrm.testsupport.logging")
public class CucumberComponentTest {
}
