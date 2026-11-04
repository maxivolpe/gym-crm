package com.gymcrm.component.steps;

import com.gymcrm.component.support.Account;
import com.gymcrm.component.support.ScenarioWorld;
import com.gymcrm.testsupport.logging.LogCapture;
import io.cucumber.java.en.Then;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Requisito no funcional de logging, lo propio de gym-crm: ningun password ni token aparece en el log, y el log SI registra
 * lo que le paso a cada persona (sin esto ultimo, "no hay passwords" seria una afirmacion vacia: un log mudo tampoco los
 * tiene). La captura y los pasos comunes (texto, nivel) estan en {@code ApplicationLogSteps}, de test-support.
 */
public class LogSteps {

    private final ScenarioWorld world;
    private final LogCapture logs;

    public LogSteps(ScenarioWorld world, LogCapture logs) {
        this.world = world;
        this.logs = logs;
    }

    @Then("the application logs mention the username of {string}")
    public void logsMentionUsername(String person) {
        assertThat(logs.messages()).as("el log deberia registrar lo que paso con %s", person)
                .anySatisfy(line -> assertThat(line).contains(world.account(person).username()));
    }

    @Then("the application logs do not contain the password of {string}")
    public void logsDoNotContainPassword(String person) {
        assertThat(logs.messages()).noneSatisfy(line -> assertThat(line).contains(world.account(person).password()));
    }

    @Then("the application logs do not contain the token of {string}")
    public void logsDoNotContainToken(String person) {
        Account account = world.account(person);
        // Alcanza con la firma (el tramo final): contiene lo que hace valido al token.
        String signature = account.token().substring(account.token().lastIndexOf('.') + 1);
        assertThat(logs.messages()).noneSatisfy(line -> assertThat(line).contains(signature));
    }
}
