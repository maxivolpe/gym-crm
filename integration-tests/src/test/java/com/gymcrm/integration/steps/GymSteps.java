package com.gymcrm.integration.steps;

import com.gymcrm.integration.support.Account;
import com.gymcrm.integration.support.IntegrationWorld;
import com.gymcrm.testsupport.api.GymApi;
import com.gymcrm.testsupport.http.ApiResponse;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * gym-crm vista como lo ve un usuario: se registran personas y se agendan y borran trainings por su API REAL (el jar
 * corriendo). Lo que gym-crm le avisa al servicio de horas al hacerlo viaja por la cola de verdad; aca solo se actua del lado
 * de gym-crm, y lo que llego al otro lado se verifica con los pasos del servicio de horas.
 */
public class GymSteps {

    private static final String SPECIALIZATION = "YOGA";
    private static final String TRAINING_NAME = "Session";
    private static final String UNKNOWN_USERNAME = "Nadie.Existe";
    private static final int CREATED = 201;
    private static final int OK = 200;

    private final IntegrationWorld world;
    private final GymApi gym;

    public GymSteps(IntegrationWorld world) {
        this.world = world;
        this.gym = new GymApi(world.http());
    }

    // ---- altas ----

    @Given("a trainee {string} is registered")
    public void registerTrainee(String alias) {
        remember(alias, gym.registerTrainee(world.firstNameOf(alias), world.lastNameOf(alias), null, null));
    }

    @Given("a trainer {string} is registered")
    public void registerTrainer(String alias) {
        remember(alias, gym.registerTrainer(world.firstNameOf(alias), world.lastNameOf(alias), SPECIALIZATION));
    }

    /** Los entrenadores de un escenario de escalado: {@code Coach1 Group}, {@code Coach2 Group}... */
    @Given("{int} coaches are registered")
    public void registerCoaches(int count) {
        for (int number = 1; number <= count; number++) {
            registerTrainer(IntegrationWorld.coachAlias(number));
        }
    }

    // ---- sesion ----

    /** El login emite un token nuevo: se guarda, asi los pasos siguientes usan el mas reciente. */
    @When("{string} logs in with their password")
    public void logsIn(String alias) {
        Account person = world.account(alias);
        ApiResponse response = gym.login(person.username(), person.password());
        world.respondedWith(response);
        assertThat(response.status()).as("login de %s: %s", alias, response).isEqualTo(OK);
        world.remember(new Account(alias, person.firstName(), person.lastName(), person.username(), person.password(),
                response.json("$.token")));
    }

    // ---- trainings ----

    @When("{string} books a training with {string} lasting {int} minutes on {string}")
    public void books(String trainee, String trainer, int minutes, String date) {
        world.respondedWith(book(world.account(trainee), trainee, trainer, minutes, date));
    }

    /** Igual que el anterior, para preparar un escenario: si gym-crm no lo acepta, el escenario no tiene sentido y falla aca. */
    @Given("{string} has booked a training with {string} lasting {int} minutes on {string}")
    public void hasBooked(String trainee, String trainer, int minutes, String date) {
        ApiResponse response = book(world.account(trainee), trainee, trainer, minutes, date);
        world.respondedWith(response);
        assertThat(response.status()).as("agendar un training de apoyo: %s", response).isEqualTo(OK);
    }

    /** Quien llama puede ser el trainee, el trainer o un tercero que no participa: gym-crm decide si lo deja. */
    @When("{string} books a training between {string} and {string} lasting {int} minutes on {string}")
    public void booksBetween(String caller, String trainee, String trainer, int minutes, String date) {
        world.respondedWith(book(world.account(caller), trainee, trainer, minutes, date));
    }

    @When("{string} books a training with a trainer that does not exist")
    public void booksWithUnknownTrainer(String trainee) {
        world.respondedWith(gym.addTraining(world.account(trainee).token(), world.account(trainee).username(),
                UNKNOWN_USERNAME, TRAINING_NAME, "2026-03-10", 30));
    }

    @When("someone without a token books a training between {string} and {string} lasting {int} minutes on {string}")
    public void booksWithoutToken(String trainee, String trainer, int minutes, String date) {
        world.respondedWith(gym.addTraining(null, world.account(trainee).username(), world.account(trainer).username(),
                TRAINING_NAME, date, minutes));
    }

    /** Un training con CADA entrenador registrado con "N coaches are registered". */
    @When("{string} books a training of {int} minutes with each coach on {string}")
    public void booksWithEachCoach(String trainee, int minutes, String date) {
        Account member = world.account(trainee);
        for (Account coach : world.coaches()) {
            ApiResponse response = book(member, trainee, coach.alias(), minutes, date);
            assertThat(response.status()).as("agendar con %s: %s", coach.alias(), response).isEqualTo(OK);
            world.respondedWith(response);
        }
    }

    /** Una rafaga seguida de trainings iguales: los avisos salen uno tras otro y el total tiene que salir exacto. */
    @When("{string} books {int} trainings with {string} lasting {int} minutes each on {string}")
    public void booksBurst(String trainee, int count, String trainer, int minutes, String date) {
        Account member = world.account(trainee);
        for (int i = 0; i < count; i++) {
            ApiResponse response = book(member, trainee, trainer, minutes, date);
            assertThat(response.status()).as("training %d de la rafaga: %s", i + 1, response).isEqualTo(OK);
            world.respondedWith(response);
        }
    }

    /** La misma rafaga, para preparar un escenario. */
    @Given("{string} has booked {int} trainings with {string} lasting {int} minutes each on {string}")
    public void hasBookedBurst(String trainee, int count, String trainer, int minutes, String date) {
        booksBurst(trainee, count, trainer, minutes, date);
    }

    @When("{string} lists their trainings")
    public void listsTrainings(String alias) {
        Account person = world.account(alias);
        world.respondedWith(gym.send("GET", "/api/trainees/" + person.username() + "/trainings", person.token(), null));
    }

    // ---- bajas ----

    /** Hard delete: arrastra los trainings del trainee y gym-crm avisa un DELETE por cada uno. */
    @When("{string} deletes their profile")
    public void deletesProfile(String alias) {
        deletesProfileOf(alias, alias);
    }

    /** Quien llama intenta borrar el perfil de OTRA persona: gym-crm tiene que negarse. */
    @When("{string} deletes the profile of {string}")
    public void deletesProfileOf(String caller, String target) {
        world.respondedWith(gym.send("DELETE", "/api/trainees/" + world.account(target).username(),
                world.account(caller).token(), null));
    }

    // ---- credenciales de servicio en gym-crm ----

    /** El token que sirve para el servicio de horas es genuino, pero no es un token de usuario de gym-crm. */
    @When("a client presents a workload service token to gym-crm asking for the profile of {string}")
    public void presentsServiceTokenToGym(String alias) {
        world.respondedWith(gym.send("GET", "/api/trainees/" + world.account(alias).username(),
                world.platform().tokens().reader(), null));
    }

    // ---- interno ----

    /** Guarda la respuesta del alta y, como es una precondicion, exige que haya salido bien (201): sin esa persona no hay escenario. */
    private void remember(String alias, ApiResponse response) {
        world.respondedWith(response);
        assertThat(response.status()).as("alta de %s: %s", alias, response).isEqualTo(CREATED);
        world.remember(new Account(alias, world.firstNameOf(alias), world.lastNameOf(alias), response.json("$.username"),
                response.json("$.password"), response.json("$.token")));
    }

    /** El trainee y el trainer se nombran por su alias del feature; {@code caller} puede ser cualquiera de los dos o un tercero. */
    private ApiResponse book(Account caller, String trainee, String trainer, int minutes, String date) {
        return gym.addTraining(caller.token(), world.account(trainee).username(), world.account(trainer).username(),
                TRAINING_NAME, date, minutes);
    }
}
