package com.gymcrm.component.steps;

import com.gymcrm.component.support.ScenarioWorld;
import io.cucumber.java.en.Then;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verificaciones sobre la ultima respuesta que dependen de las PERSONAS del escenario: los usernames reales llevan el
 * sufijo del escenario, asi que el feature los nombra por persona ("the username of Ana Lopez"). Los pasos que sirven
 * para cualquier servicio (un campo, el tamano de una lista, cabeceras) estan en {@code HttpResponseSteps}, de test-support.
 */
public class ResponseSteps {

    private final ScenarioWorld world;

    public ResponseSteps(ScenarioWorld world) {
        this.world = world;
    }

    @Then("the response field {string} is the username of {string}")
    public void fieldIsUsernameOf(String path, String person) {
        assertThat(world.response().<String>json(path)).isEqualTo(world.account(person).username());
    }

    @Then("the response list {string} contains the username of {string}")
    public void listContainsUsernameOf(String path, String person) {
        assertThat(list(path)).as("lista %s de %s", path, world.response()).contains(world.account(person).username());
    }

    @Then("the response list {string} does not contain the username of {string}")
    public void listDoesNotContainUsernameOf(String path, String person) {
        assertThat(list(path)).as("lista %s de %s", path, world.response())
                .doesNotContain(world.account(person).username());
    }

    private List<Object> list(String path) {
        return world.response().<List<Object>>json(path);
    }
}
