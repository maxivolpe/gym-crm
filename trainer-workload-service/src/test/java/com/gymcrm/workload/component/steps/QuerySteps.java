package com.gymcrm.workload.component.steps;

import com.gymcrm.workload.component.support.ScenarioWorld;
import com.gymcrm.workload.component.support.Trainer;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * La puerta de consulta: la API REST de solo lectura, llamada como lo hace un cliente de servicio, con un token con el
 * scope {@code workload:read}. Las verificaciones genericas (status, campos, listas) son las de test-support; aca estan
 * las que nombran trainers por persona, porque sus usernames reales llevan el sufijo del escenario.
 */
public class QuerySteps {

    private static final String WORKLOADS = "/api/trainer-workloads";
    private static final String TRANSACTION_ID_HEADER = "X-Transaction-Id";

    private final ScenarioWorld world;

    public QuerySteps(ScenarioWorld world) {
        this.world = world;
    }

    @When("a reader asks for the workload of {string}")
    public void asksForWorkload(String trainer) {
        get(WORKLOADS + "/" + world.trainer(trainer).username());
    }

    @When("a reader asks for the workload of {string} in the year {int} and month {int}")
    public void asksForMonth(String trainer, int year, int month) {
        get(WORKLOADS + "/" + world.trainer(trainer).username() + "/years/" + year + "/months/" + month);
    }

    /** El mismo id que mando el cliente vuelve en la respuesta: asi el cliente sigue su pedido en los logs. */
    @When("a reader asks for the workload of {string} quoting the transaction id {string}")
    public void asksQuotingTransactionId(String trainer, String transactionId) {
        String token = world.tokens().reader();
        world.usedToken(token);
        world.respondedWith(world.http().get(WORKLOADS + "/" + world.trainer(trainer).username())
                .bearer(token).header(TRANSACTION_ID_HEADER, transactionId).send());
    }

    /** Busca por el nombre del trainer del escenario: {@code "Carlos Diaz"} es el nombre exacto con el sufijo del escenario. */
    @When("a reader searches for the trainers named {string}")
    public void searchesByName(String trainer) {
        Trainer person = world.trainer(trainer);
        searchesByFirstAndLastName(person.firstName(), person.lastName());
    }

    /** Busca con los valores tal cual, sin sufijo: para nombres que no existen, en blanco o a medio escribir. */
    @When("a reader searches for the trainers with the first name {string} and the last name {string}")
    public void searchesByFirstAndLastName(String firstName, String lastName) {
        get(WORKLOADS + "?firstName=" + encode(firstName) + "&lastName=" + encode(lastName));
    }

    @Then("the response field {string} is the username of {string}")
    public void fieldIsUsernameOf(String path, String trainer) {
        assertThat(world.response().<String>json(path)).isEqualTo(world.trainer(trainer).username());
    }

    @Then("the response usernames in {string} are, in order, those of {string}")
    public void usernamesInOrder(String path, String trainers) {
        List<String> expected = Arrays.stream(trainers.split(",")).map(String::trim)
                .map(alias -> world.trainer(alias).username()).toList();
        assertThat(world.response().<List<String>>json(path)).containsExactlyElementsOf(expected);
    }

    private void get(String path) {
        String token = world.tokens().reader();
        world.usedToken(token);
        world.respondedWith(world.http().get(path).bearer(token).send());
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
