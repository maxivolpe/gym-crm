package com.gymcrm.component.steps;

import com.gymcrm.component.support.Account;
import com.gymcrm.component.support.ScenarioWorld;
import com.gymcrm.testsupport.api.Json;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Cosas que una persona ya registrada hace con su token: ver, actualizar o borrar su perfil, cambiar el estado, el
 * password, cerrar sesion. Para todo lo demas esta el pedido generico ({@code "Ana Lopez" sends a GET request to ...}),
 * cuyo camino y cuerpo aceptan {@code {Nombre Apellido}} en lugar del username de otra persona.
 */
public class AuthorizedRequestSteps {

    private final ScenarioWorld world;

    public AuthorizedRequestSteps(ScenarioWorld world) {
        this.world = world;
    }

    // ---- pedido generico ----

    @When("{string} sends a {word} request to {string}")
    public void send(String person, String method, String path) {
        sendAs(person, method, path, null);
    }

    @When("{string} sends a {word} request to {string} with the JSON body:")
    public void sendWithJsonBody(String person, String method, String path, String body) {
        sendAs(person, method, path, body);
    }

    /** La misma idea con el cuerpo en una sola linea (entre comillas simples): sirve en las tablas de un Scenario Outline. */
    @When("{string} sends a {word} request to {string} with the JSON body {string}")
    public void sendWithInlineJsonBody(String person, String method, String path, String body) {
        sendAs(person, method, path, body);
    }

    // ---- el perfil propio ----

    @When("{string} views their own profile")
    public void viewsOwnProfile(String person) {
        sendAs(person, "GET", world.account(person).profilePath(), null);
    }

    @When("{string} updates their own profile with the JSON body:")
    public void updatesOwnProfile(String person, String body) {
        sendAs(person, "PUT", world.account(person).profilePath(), body);
    }

    @When("{string} sets their own active status to {word}")
    public void setsOwnActiveStatus(String person, String active) {
        sendAs(person, "PATCH", world.account(person).profilePath() + "/status",
                Json.object("isActive", Boolean.valueOf(active)));
    }

    @When("{string} deletes their own profile")
    public void deletesOwnProfile(String person) {
        sendAs(person, "DELETE", world.account(person).profilePath(), null);
    }

    // ---- sesion y password ----

    @When("{string} logs out")
    public void logsOut(String person) {
        sendAs(person, "POST", "/api/auth/logout", null);
    }

    /** Abre OTRA sesion de la misma persona: un login nuevo da un token nuevo, que queda bajo {@code sessionAlias}. */
    @Given("{string} has logged in again as {string}")
    public void hasLoggedInAgain(String person, String sessionAlias) {
        Account account = world.account(person);
        var login = world.gym().login(account.username(), account.password());
        assertThat(login.status()).as("segundo login de %s: %s", person, login).isEqualTo(200);
        world.remember(sessionAlias, account.withToken(login.json("$.token")));
    }

    @When("{string} changes their password to {string}")
    public void changesPassword(String person, String newPassword) {
        changesPasswordFrom(person, world.account(person).password(), newPassword);
    }

    @When("{string} changes their password from {string} to {string}")
    public void changesPasswordFrom(String person, String oldPassword, String newPassword) {
        Account account = world.account(person);
        world.respondedWith(world.gym().changePassword(account.token(), account.username(), oldPassword, newPassword));
    }

    // ---- interno ----

    private void sendAs(String person, String method, String path, String body) {
        world.respondedWith(world.gym().send(method, world.expand(path), world.account(person).token(),
                body == null ? null : world.expand(body)));
    }
}
