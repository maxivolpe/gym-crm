package com.gymcrm.integration.steps;

import com.gymcrm.integration.platform.Platform;
import com.gymcrm.integration.platform.ServiceTokens;
import com.gymcrm.integration.support.Account;
import com.gymcrm.integration.support.Eventually;
import com.gymcrm.integration.support.IntegrationWorld;
import com.gymcrm.testsupport.http.ApiClient;
import com.gymcrm.testsupport.http.ApiResponse;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * trainer-workload-service vista desde afuera: su API REAL de consulta (el jar corriendo), con un token de servicio. Lo
 * que gym-crm le avisa llega por la cola de forma asincronica, asi que las verificaciones de "que horas tiene" ESPERAN
 * (con tope) a que el valor aparezca, en vez de adivinar una pausa.
 */
public class WorkloadSteps {

    private static final String WORKLOADS = "/api/trainer-workloads/";
    private static final String NO_TOKEN = "no token";
    private static final String USER_TOKEN = "a gym-crm user token";
    private static final int NOT_FOUND = 404;

    private final IntegrationWorld world;

    public WorkloadSteps(IntegrationWorld world) {
        this.world = world;
    }

    // ---- consultas ----

    @When("a reader asks the workload service for the workload of {string}")
    public void asksForWorkload(String trainer) {
        world.respondedWith(get(WORKLOADS + world.account(trainer).username(), world.platform().tokens().reader()));
    }

    @When("a reader asks the workload service for the workload of {string} in the year {int} and month {int}")
    public void asksForMonth(String trainer, int year, int month) {
        world.respondedWith(month(trainer, year, month));
    }

    /**
     * Una consulta con las credenciales que se digan, una por defecto posible de un token (ver {@link ServiceTokens}); el
     * token de un usuario de gym-crm es genuino pero NO esta hecho para este servicio.
     */
    @When("a client presenting {string} asks the workload service for the workload of {string}")
    public void asksWithCredentials(String credentials, String trainer) {
        ServiceTokens tokens = world.platform().tokens();
        String path = WORKLOADS + world.account(trainer).username();
        ApiClient.Request request = world.platform().workloadHttp().get(path);
        world.respondedWith(switch (credentials) {
            case NO_TOKEN -> request.send();
            case USER_TOKEN -> request.bearer(world.account(trainer).token()).send();
            case "an expired token" -> request.bearer(tokens.expired()).send();
            case "a token signed with another key" -> request.bearer(tokens.signedWithAnotherKey()).send();
            case "a token for another service" -> request.bearer(tokens.forAnotherService()).send();
            case "a token without the workload scope" -> request.bearer(tokens.withScope("other:scope")).send();
            default -> throw new IllegalArgumentException("Credenciales desconocidas en el feature: " + credentials);
        });
    }

    // ---- lo que se espera ver ----

    /** Espera a que las horas del mes lleguen al valor pedido: el aviso viaja por la cola y se aplica de forma asincronica. */
    @Then("the workload service reports {int} minutes for {string} in the year {int} and month {int}")
    public void reportsMinutes(int expected, String trainer, int year, int month) {
        awaitMinutes(world.platform().workloadHttp(), expected, trainer, year, month);
    }

    /** La segunda instancia atiende sola: sirve cuando la primera esta caida. */
    @Then("the second instance of the workload service reports {int} minutes for {string} in the year {int} and month {int}")
    public void secondInstanceReports(int expected, String trainer, int year, int month) {
        awaitMinutes(world.platform().secondWorkloadHttp(), expected, trainer, year, month);
    }

    /** Cada entrenador del escenario de escalado tiene EXACTAMENTE esos minutos: ni un aviso perdido ni uno contado dos veces. */
    @Then("every coach has {int} minutes in the year {int} and month {int}")
    public void everyCoachHas(int expected, int year, int month) {
        for (Account coach : world.coaches()) {
            reportsMinutes(expected, coach.alias(), year, month);
        }
    }

    /** Las dos instancias leen la misma base: preguntarle a cualquiera da lo mismo. */
    @Then("both instances of the workload service report {int} minutes for {string} in the year {int} and month {int}")
    public void bothInstancesReport(int expected, String trainer, int year, int month) {
        awaitMinutes(world.platform().workloadHttp(), expected, trainer, year, month);
        awaitMinutes(world.platform().secondWorkloadHttp(), expected, trainer, year, month);
    }

    /** El resumen que se acaba de consultar es el de esa persona: usuario, nombre y estado tal como los dio de alta gym-crm. */
    @Then("the workload summary belongs to the active trainer {string}")
    public void summaryBelongsTo(String trainer) {
        Account person = world.account(trainer);
        ApiResponse response = world.response();
        assertThat(response.<String>json("$.trainerUsername")).isEqualTo(person.username());
        assertThat(response.<String>json("$.trainerFirstName")).isEqualTo(person.firstName());
        assertThat(response.<String>json("$.trainerLastName")).isEqualTo(person.lastName());
        assertThat(response.<Boolean>json("$.trainerStatus")).isTrue();
    }

    /** La cola quedo vacia: todo lo que gym-crm avisa se aplico (un mensaje sigue en la cola hasta que se confirma). */
    @Then("the workload service has processed everything announced")
    public void hasProcessedEverything() {
        Eventually.soon(() -> assertThat(world.platform().queue().depth(Platform.WORKLOAD_QUEUE))
                .as("avisos que siguen en la cola %s", Platform.WORKLOAD_QUEUE).isZero());
    }

    /** Despues de procesar todo lo anunciado, ese trainer sigue sin existir para el servicio: nunca le llego nada. */
    @Then("the workload service has no record of {string}")
    public void hasNoRecordOf(String trainer) {
        hasProcessedEverything();
        ApiResponse response = get(WORKLOADS + world.account(trainer).username(), world.platform().tokens().reader());
        assertThat(response.status()).as("el servicio no deberia conocer a %s: %s", trainer, response).isEqualTo(NOT_FOUND);
    }

    // ---- interno ----

    /** Espera a que ESA instancia del servicio de horas informe los minutos esperados del mes: el aviso se aplica de forma asincronica. */
    private void awaitMinutes(ApiClient instance, int expected, String trainer, int year, int month) {
        String path = monthPath(trainer, year, month);
        String token = world.platform().tokens().reader();
        Eventually.soon(() -> {
            ApiResponse response = instance.get(path).bearer(token).send();
            assertThat(response.status()).as("consulta del mes: %s", response).isEqualTo(200);
            assertThat(response.<Integer>json("$.trainingSummaryDuration"))
                    .as("minutos de %s en %d-%d", trainer, year, month).isEqualTo(expected);
        });
    }

    private ApiResponse month(String trainer, int year, int month) {
        return get(monthPath(trainer, year, month), world.platform().tokens().reader());
    }

    private String monthPath(String trainer, int year, int month) {
        return WORKLOADS + world.account(trainer).username() + "/years/" + year + "/months/" + month;
    }

    private ApiResponse get(String path, String token) {
        return world.platform().workloadHttp().get(path).bearer(token).send();
    }
}
