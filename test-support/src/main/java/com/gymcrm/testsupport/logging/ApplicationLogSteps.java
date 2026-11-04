package com.gymcrm.testsupport.logging;

import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.en.Then;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Requisito no funcional de logging, en su parte comun a los servicios que corren DENTRO de la JVM del test: se captura lo
 * que la aplicacion escribe durante cada escenario ({@link LogCapture}) y se afirma que el log SI registra lo que paso (con
 * su nivel) y que cierto texto no aparece. Lo propio de cada servicio (que no aparezca SU password, SU token) esta en los
 * pasos de log de ese modulo, que reciben la misma {@link LogCapture}.
 *
 * <p>Un modulo usa estos pasos si agrega este paquete a su {@code glue} y declara un bean {@code LogCapture} por escenario.</p>
 */
public class ApplicationLogSteps {

    private final LogCapture logs;

    public ApplicationLogSteps(LogCapture logs) {
        this.logs = logs;
    }

    @Before
    public void startCapturing() {
        logs.start();
    }

    @After
    public void stopCapturing() {
        logs.stop();
    }

    @Then("the application logs contain the text {string}")
    public void logsContainText(String text) {
        assertThat(logs.messages()).as("el log deberia registrar '%s'", text)
                .anySatisfy(line -> assertThat(line).contains(text));
    }

    /** El nivel importa: un 401 es una advertencia (WARN), un hecho aplicado es informacion (INFO), un detalle interno es DEBUG. */
    @Then("the application logs contain a {word} line with the text {string}")
    public void logsContainLevelAndText(String level, String text) {
        assertThat(logs.lines()).as("el log deberia tener una linea %s con '%s'", level, text)
                .anySatisfy(line -> {
                    assertThat(line.level()).isEqualTo(level);
                    assertThat(line.message()).contains(text);
                });
    }

    @Then("the application logs do not contain the text {string}")
    public void logsDoNotContainText(String text) {
        assertThat(logs.messages()).noneSatisfy(line -> assertThat(line).contains(text));
    }
}
