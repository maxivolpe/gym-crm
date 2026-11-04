package com.gymcrm.integration;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectClasspathResource;
import org.junit.platform.suite.api.Suite;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;

/**
 * Punto de entrada de los tests de INTEGRACION (Task_Testing, punto 2): lanza todos los escenarios de
 * {@code src/test/resources/features} con el motor de Cucumber. Se llama {@code *IT} para que lo ejecute Failsafe, en la fase
 * {@code verify}, despues de empaquetar los jars que se levantan.
 *
 * <p>Un test de integracion prueba que los servicios funcionan JUNTOS: aca corren el jar real del broker, el del servicio de
 * horas y el de gym-crm (procesos aparte, hablandose por la cola de verdad) y los escenarios actuan solo desde afuera, por las
 * APIs REST y la cola, como lo haria un cliente. Que cada servicio por separado cumple su contrato lo prueban los tests de
 * componente.</p>
 *
 * <p>Seleccion desde la linea de comandos, por etiquetas (ver el README): por ejemplo
 * {@code mvn -pl integration-tests verify -Dcucumber.filter.tags="@resilience"} corre solo las caidas y recuperaciones, y
 * {@code -Dcucumber.filter.tags="@negative"} solo los casos de error.</p>
 */
@Suite
@IncludeEngines("cucumber")
@SelectClasspathResource("features")
// Los pasos propios de la integracion y los que comparten los modulos de test: HTTP (status, cabeceras, JSON) y mensajes muertos.
@ConfigurationParameter(key = GLUE_PROPERTY_NAME,
        value = "com.gymcrm.integration,com.gymcrm.testsupport.cucumber,com.gymcrm.testsupport.queue")
public class PlatformIT {
}
