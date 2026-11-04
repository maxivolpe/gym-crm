package com.gymcrm.component.steps;

import com.gymcrm.component.support.Account;
import com.gymcrm.component.support.Formats;
import com.gymcrm.component.support.ScenarioWorld;
import com.gymcrm.testsupport.http.ApiResponse;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** Login y bloqueo por fuerza bruta: iniciar sesion, fallar a proposito y dejar pasar el tiempo. */
public class AuthenticationSteps {

    private static final String WRONG_PASSWORD = "definitely-not-the-password";
    private static final Duration LOCK_DURATION = Duration.ofMinutes(5);

    private final ScenarioWorld world;

    public AuthenticationSteps(ScenarioWorld world) {
        this.world = world;
    }

    // ---- Given ----

    /** Cada intento fallido tiene que ser un 401 normal: el bloqueo recien empieza DESPUES del tercero. */
    @Given("{string} has failed to log in {int} times")
    public void hasFailedToLogIn(String person, int times) {
        Account account = world.account(person);
        for (int attempt = 1; attempt <= times; attempt++) {
            ApiResponse response = world.gym().login(account.username(), WRONG_PASSWORD);
            assertThat(response.status()).as("intento fallido %d de %s: %s", attempt, person, response).isEqualTo(401);
        }
    }

    /** Adivinar la clave actual al cambiar el password cuenta igual que adivinarla al iniciar sesion. */
    @Given("{string} has failed to change their password {int} times")
    public void hasFailedToChangePassword(String person, int times) {
        Account account = world.account(person);
        for (int attempt = 1; attempt <= times; attempt++) {
            ApiResponse response = world.gym().changePassword(account.token(), account.username(), WRONG_PASSWORD,
                    "Another-N3w-password");
            assertThat(response.status()).as("intento fallido %d de %s: %s", attempt, person, response).isEqualTo(401);
        }
    }

    // ---- When ----

    @When("{string} logs in with the generated password")
    public void logsInWithGeneratedPassword(String person) {
        Account account = world.account(person);
        world.respondedWith(world.gym().login(account.username(), account.password()));
    }

    @When("{string} logs in with the password {string}")
    public void logsInWithPassword(String person, String password) {
        world.respondedWith(world.gym().login(world.account(person).username(), password));
    }

    /** Un username que no existe: el sufijo del escenario evita que dos escenarios se bloqueen entre si. */
    @When("someone logs in as {string} with the password {string}")
    public void someoneLogsIn(String username, String password) {
        world.respondedWith(world.gym().login(world.unique(username), password));
    }

    @When("{int} minutes go by")
    public void minutesGoBy(int minutes) {
        world.clock().advance(Duration.ofMinutes(minutes));
    }

    @When("{int} seconds go by")
    public void secondsGoBy(int seconds) {
        world.clock().advance(Duration.ofSeconds(seconds));
    }

    @When("the error detail is noted")
    public void errorDetailIsNoted() {
        world.note(world.response().json("$.detail"));
    }

    // ---- Then ----

    @Then("the response contains a login token")
    public void responseContainsLoginToken() {
        ApiResponse response = world.response();
        assertThat(response.<String>json("$.token")).matches(Formats.JWT);
        assertThat(response.<String>json("$.tokenType")).isEqualTo("Bearer");
        assertThat(response.<Integer>json("$.expiresIn")).isPositive();
    }

    @Then("the response contains no token")
    public void responseContainsNoToken() {
        assertThat(world.response().hasJson("$.token")).isFalse();
    }

    @Then("the error detail is the same as the one noted")
    public void errorDetailIsTheSame() {
        assertThat(world.response().<String>json("$.detail")).isEqualTo(world.note());
    }

    /** El 429 dice en segundos cuanto falta para que el bloqueo termine (nunca mas que el bloqueo entero). */
    @Then("the response says when to retry")
    public void responseSaysWhenToRetry() {
        String retryAfter = world.response().header("Retry-After").orElseThrow();
        assertThat(Long.parseLong(retryAfter)).isPositive().isLessThanOrEqualTo(LOCK_DURATION.toSeconds());
    }

    /** Comprobacion de punta a punta: las credenciales que devolvio un alta sirven de verdad para entrar. */
    @Then("{string} can log in with the generated password")
    public void canLogInWithGeneratedPassword(String person) {
        logsInWithGeneratedPassword(person);
        assertThat(world.response().status()).as("login de %s: %s", person, world.response()).isEqualTo(200);
    }

    @Then("the token can be used to read the profile of {string}")
    public void tokenCanReadProfile(String person) {
        String token = world.response().json("$.token");
        Account account = world.account(person);
        ApiResponse profile = world.gym().send("GET", account.profilePath(), token, null);
        assertThat(profile.status()).as("perfil leido con el token del login: %s", profile).isEqualTo(200);
    }
}
