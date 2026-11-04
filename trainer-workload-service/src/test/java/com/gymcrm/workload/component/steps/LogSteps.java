package com.gymcrm.workload.component.steps;

import com.gymcrm.testsupport.logging.LogCapture;
import com.gymcrm.workload.component.support.ScenarioWorld;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Requisito no funcional de logging, lo propio de trainer-workload-service: ningun token ni dato sensible aparece, el log SI
 * registra lo que le paso a cada trainer y el id de transaccion que trae el aviso de gym-crm llega a las lineas de log de
 * este servicio (para seguir una operacion de punta a punta con un solo {@code grep}). La captura y los pasos comunes
 * (texto, nivel) estan en {@code ApplicationLogSteps}, de test-support.
 */
public class LogSteps {

    private static final String TRANSACTION_ID_KEY = "transactionId";
    // El contenedor JMS loguea una linea con este texto por cada intento fallido de aplicar un aviso.
    private static final String FAILED_ATTEMPT = "No se pudo procesar un aviso";

    private final ScenarioWorld world;
    private final LogCapture logs;

    public LogSteps(ScenarioWorld world, LogCapture logs) {
        this.world = world;
        this.logs = logs;
    }

    @Then("the application logs mention the username of {string}")
    public void logsMentionUsername(String trainer) {
        assertThat(logs.messages()).as("el log deberia registrar lo que paso con %s", trainer)
                .anySatisfy(line -> assertThat(line).contains(world.trainer(trainer).username()));
    }

    @Then("the application logs do not contain the token that was used")
    public void logsDoNotContainToken() {
        List<String> evidence = evidenceOf(world.lastToken());
        assertThat(evidence).as("tramos del token a buscar en el log").isNotEmpty();
        for (String part : evidence) {
            assertThat(logs.messages()).noneSatisfy(line -> assertThat(line).contains(part));
        }
    }

    /**
     * Lo que identifica al token: su cuerpo y su firma (el encabezado es igual en todos). Un token que no tiene esas tres
     * partes (el malformado) se busca entero. Nunca un tramo vacio: el texto vacio esta contenido en cualquier linea, y un
     * token sin firma (el {@code alg=none}) dejaria la busqueda "cumplida" sin buscar nada.
     */
    private static List<String> evidenceOf(String token) {
        String[] parts = token.split("\\.", -1);
        List<String> candidates = parts.length == 3 ? List.of(parts[1], parts[2]) : List.of(token);
        return candidates.stream().filter(part -> !part.isBlank()).toList();
    }

    /** El aviso trae el id de la transaccion de gym-crm: el servicio lo adopta y lo pone en el MDC de cada linea que escribe. */
    @Then("the application logs carry the transaction id of the announcements")
    public void logsCarryAnnouncementsTransactionId() {
        logsCarryTransactionId(world.scenarioId());
    }

    /** El id que mando quien consulta (cabecera X-Transaction-Id) tambien queda en las lineas de log de su pedido. */
    @Then("the application logs carry the transaction id {string}")
    public void logsCarryTransactionId(String transactionId) {
        assertThat(logs.lines()).as("lineas de log con el id de transaccion %s", transactionId)
                .anySatisfy(line -> assertThat(line.mdc()).containsEntry(TRANSACTION_ID_KEY, transactionId));
    }

    /** Sirve para saber que el servicio YA intento aplicar el aviso (y fallo) antes de devolverle la base. */
    @When("the service has failed to apply an announcement at least once")
    public void serviceHasFailedOnce() {
        await().atMost(Duration.ofSeconds(20)).pollInterval(Duration.ofMillis(100)).pollInSameThread().untilAsserted(() ->
                assertThat(logs.messages()).anySatisfy(line -> assertThat(line).contains(FAILED_ATTEMPT)));
    }
}
