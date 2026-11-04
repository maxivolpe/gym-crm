package com.gymcrm.integration.steps;

import com.gymcrm.integration.platform.Platform;
import com.gymcrm.integration.support.Account;
import com.gymcrm.integration.support.Eventually;
import com.gymcrm.integration.support.IntegrationWorld;
import io.cucumber.java.en.Then;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Los logs de los procesos REALES: lo que cada servicio escribio en su salida. Sirven para dos cosas que solo se ven con la
 * plataforma entera corriendo: que el id de una transaccion se puede seguir de un servicio al otro (gym-crm se lo pasa al
 * servicio de horas dentro del mensaje) y que ningun secreto (password, token, clave) termina escrito en un log.
 */
public class LogSteps {

    private static final List<String> SERVICES = List.of("gym-crm", "trainer-workload-service", "message-broker");

    private final IntegrationWorld world;

    public LogSteps(IntegrationWorld world) {
        this.world = world;
    }

    // ---- trazabilidad ----

    /** El id anotado con "the transaction id is noted" aparece en el log del servicio: se espera, el consumo es asincronico. */
    @Then("the transaction id noted appears in the log of {string}")
    public void idAppearsInLog(String service) {
        String id = world.note();
        Eventually.soon(() -> assertThat(log(service)).as("log de %s", service).contains(id));
    }

    /** Una MISMA linea con el id y ese texto: el id no esta solo por casualidad, acompana al hecho que se cuenta. */
    @Then("the log of {string} has a line with the transaction id noted and the text {string}")
    public void lineWithIdAndText(String service, String text) {
        String id = world.note();
        Eventually.soon(() -> assertThat(Arrays.stream(log(service).split("\\R")))
                .as("lineas de %s con el id %s y el texto '%s'", service, id, text)
                .anyMatch(line -> line.contains(id) && line.contains(text)));
    }

    // ---- secretos ----

    @Then("no log contains the password of {string}")
    public void noLogHasPassword(String alias) {
        assertNoLogContains(world.account(alias).password(), "el password de " + alias);
    }

    /** Del token se busca la firma (lo unico que no se repite entre tokens): si apareciera completo o cortado, esta. */
    @Then("no log contains the token of {string}")
    public void noLogHasToken(String alias) {
        Account person = world.account(alias);
        assertNoLogContains(person.token().substring(person.token().lastIndexOf('.') + 1), "el token de " + alias);
    }

    @Then("no log contains the secrets of the platform")
    public void noLogHasPlatformSecrets() {
        for (String secret : world.platform().secrets()) {
            assertNoLogContains(secret, "un secreto de la plataforma (largo " + secret.length() + ")");
        }
    }

    // ---- interno ----

    private void assertNoLogContains(String secret, String description) {
        for (String service : SERVICES) {
            // No se repite el secreto en el mensaje del fallo: el reporte tambien es un lugar donde no debe aparecer.
            assertThat(log(service).contains(secret)).as("el log de %s contiene %s", service, description).isFalse();
        }
    }

    private String log(String service) {
        return Platform.get().service(service).log();
    }
}
