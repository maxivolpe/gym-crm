package com.gymcrm.component.steps;

import com.gymcrm.component.support.Account;
import com.gymcrm.component.support.Role;
import com.gymcrm.component.support.ScenarioWorld;
import com.gymcrm.testsupport.api.Json;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Trainings: agendarlos, listarlos con filtros, el catalogo de tipos y la lista de trainers de un trainee. */
public class TrainingSteps {

    private final ScenarioWorld world;

    public TrainingSteps(ScenarioWorld world) {
        this.world = world;
    }

    // ---- agendar ----

    @Given("{string} has scheduled a training {string} on {string} with {string} lasting {int} minutes")
    public void hasScheduled(String caller, String name, String date, String partner, int minutes) {
        schedulesWithPartner(caller, name, date, partner, minutes);
        assertThat(world.response().status()).as("precondicion, agendar '%s': %s", name, world.response()).isEqualTo(200);
    }

    /** Quien es el trainee y quien el trainer se deduce del tipo de perfil de cada uno. */
    @When("{string} schedules a training {string} on {string} with {string} lasting {int} minutes")
    public void schedulesWithPartner(String caller, String name, String date, String partner, int minutes) {
        Account callerAccount = world.account(caller);
        Account partnerAccount = world.account(partner);
        assertThat(List.of(callerAccount.role(), partnerAccount.role()))
                .as("%s y %s deberian ser un trainee y un trainer", caller, partner)
                .containsExactlyInAnyOrder(Role.TRAINEE, Role.TRAINER);
        boolean callerIsTrainee = callerAccount.role() == Role.TRAINEE;
        schedulesBetween(caller, name, date, callerIsTrainee ? caller : partner, callerIsTrainee ? partner : caller,
                minutes);
    }

    @When("{string} schedules a training {string} on {string} between trainee {string} and trainer {string} lasting {int} minutes")
    public void schedulesBetween(String caller, String name, String date, String trainee, String trainer, int minutes) {
        world.respondedWith(world.gym().addTraining(world.account(caller).token(), world.usernameOf(trainee),
                world.usernameOf(trainer), name, date, minutes));
    }

    // ---- consultar ----

    @When("{string} lists their trainings")
    public void listsTheirTrainings(String person) {
        listsTheirTrainingsFiltered(person, "");
    }

    /** {@code filters} es el query string tal cual: {@code periodFrom=2026-03-01&trainerName=lucia}. */
    @When("{string} lists their trainings filtered by {string}")
    public void listsTheirTrainingsFiltered(String person, String filters) {
        Account account = world.account(person);
        String query = filters.isEmpty() ? "" : "?" + filters;
        world.respondedWith(world.gym().send("GET", account.profilePath() + "/trainings" + query, account.token(), null));
    }

    @When("{string} lists the training types")
    public void listsTrainingTypes(String person) {
        world.respondedWith(world.gym().send("GET", "/api/training-types", world.account(person).token(), null));
    }

    @When("{string} lists the trainers not assigned to them")
    public void listsUnassignedTrainers(String person) {
        Account account = world.account(person);
        world.respondedWith(world.gym().send("GET", account.profilePath() + "/unassigned-trainers", account.token(), null));
    }

    /** {@code trainers} son personas separadas por coma; vacio deja al trainee sin ningun trainer. */
    @When("{string} replaces their trainers with {string}")
    public void replacesTheirTrainers(String person, String trainers) {
        List<Object> references = Arrays.stream(trainers.split(","))
                .map(String::trim).filter(name -> !name.isEmpty())
                .map(name -> (Object) Map.of("trainerUsername", world.usernameOf(name)))
                .toList();
        Account account = world.account(person);
        world.respondedWith(world.gym().send("PUT", account.profilePath() + "/trainers", account.token(),
                Json.object("trainersList", references)));
    }
}
