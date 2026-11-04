package com.gymcrm.component.steps;

import com.gymcrm.component.support.Account;
import com.gymcrm.component.support.Formats;
import com.gymcrm.component.support.Role;
import com.gymcrm.component.support.ScenarioWorld;
import com.gymcrm.testsupport.http.ApiResponse;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Altas de perfiles. En el feature las personas se nombran como "Ana Lopez"; aca se separan en nombre y apellido (el
 * apellido con el sufijo propio del escenario, ver {@link ScenarioWorld}) y la cuenta creada se recuerda bajo ese mismo
 * alias, para que los pasos siguientes puedan actuar como esa persona.
 */
public class RegistrationSteps {

    private static final int GENERATED_PASSWORD_LENGTH = 10;

    private final ScenarioWorld world;

    public RegistrationSteps(ScenarioWorld world) {
        this.world = world;
    }

    // ---- Given: precondiciones (el alta tiene que salir bien) ----

    @Given("a trainee {string} is registered")
    public void traineeIsRegistered(String person) {
        String[] name = splitName(person);
        registerTrainee(name[0], name[1], null, null);
        assertThat(world.response().status()).as("alta de la precondicion: %s", world.response()).isEqualTo(201);
    }

    @Given("a trainer {string} is registered with specialization {string}")
    public void trainerIsRegistered(String person, String specialization) {
        String[] name = splitName(person);
        registerTrainer(name[0], name[1], specialization);
        assertThat(world.response().status()).as("alta de la precondicion: %s", world.response()).isEqualTo(201);
    }

    // ---- When: lo que se prueba ----

    @When("a trainee registers with first name {string} and last name {string}")
    public void traineeRegisters(String firstName, String lastName) {
        registerTrainee(firstName, lastName, null, null);
    }

    @When("a trainee registers with first name {string}, last name {string}, birth date {string} and address {string}")
    public void traineeRegistersWithOptionalData(String firstName, String lastName, String birthDate, String address) {
        registerTrainee(firstName, lastName, birthDate, address);
    }

    @When("a trainee registers with a first name of {int} characters")
    public void traineeRegistersWithFirstNameOfLength(int length) {
        registerTrainee("A".repeat(length), "Lopez", null, null);
    }

    @When("a trainee registers with a last name of {int} characters")
    public void traineeRegistersWithLastNameOfLength(int length) {
        remember(Role.TRAINEE, "Ana Largo", world.gym().registerTrainee("Ana", world.uniqueOfLength(length), null, null));
    }

    @When("a trainer registers with first name {string}, last name {string} and specialization {string}")
    public void trainerRegisters(String firstName, String lastName, String specialization) {
        registerTrainer(firstName, lastName, specialization);
    }

    // ---- Then: lo que devolvio el alta ----

    @Then("the username is {string} and {string} joined by a dot")
    public void usernameIsNamesJoined(String firstName, String lastName) {
        assertThat(world.response().<String>json("$.username")).isEqualTo(firstName + "." + world.unique(lastName));
    }

    @Then("the username is the one of {string} followed by the serial number {int}")
    public void usernameIsFollowedBySerial(String person, int serial) {
        assertThat(world.response().<String>json("$.username")).isEqualTo(world.account(person).username() + serial);
    }

    @Then("the generated password has 10 alphanumeric characters")
    public void passwordHasTenCharacters() {
        assertThat(world.response().<String>json("$.password"))
                .hasSize(GENERATED_PASSWORD_LENGTH).matches("[A-Za-z0-9]+");
    }

    @Then("the response contains a registration token")
    public void responseContainsToken() {
        assertThat(world.response().<String>json("$.token")).matches(Formats.JWT);
    }

    // ---- internos ----

    private void registerTrainee(String firstName, String lastName, String birthDate, String address) {
        remember(Role.TRAINEE, firstName + " " + lastName,
                world.gym().registerTrainee(firstName, world.unique(lastName), birthDate, address));
    }

    private void registerTrainer(String firstName, String lastName, String specialization) {
        remember(Role.TRAINER, firstName + " " + lastName,
                world.gym().registerTrainer(firstName, world.unique(lastName), specialization));
    }

    /** Guarda la respuesta y, si el alta salio bien (201), la cuenta nueva bajo el alias de la persona. */
    private void remember(Role role, String person, ApiResponse response) {
        world.respondedWith(response);
        if (response.status() == 201) {
            world.remember(person, new Account(role, response.json("$.username"), response.json("$.password"),
                    response.json("$.token")));
        }
    }

    private static String[] splitName(String person) {
        String[] name = person.split(" ", 2);
        assertThat(name).as("'%s' deberia ser 'Nombre Apellido'", person).hasSize(2);
        return name;
    }
}
