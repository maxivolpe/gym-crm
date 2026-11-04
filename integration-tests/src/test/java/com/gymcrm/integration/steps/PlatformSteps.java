package com.gymcrm.integration.steps;

import com.gymcrm.integration.platform.ServiceProcess;
import com.gymcrm.integration.support.Eventually;
import com.gymcrm.integration.support.IntegrationWorld;
import com.gymcrm.testsupport.http.ApiClient;
import com.gymcrm.testsupport.http.ApiResponse;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lo que le pasa a la plataforma: un servicio, el broker o la base se caen y vuelven. Cada pieza es un proceso (o, la base,
 * un servidor en la JVM del test) que se apaga de verdad, no un simulacro: lo que se comprueba es lo que el resto de la
 * plataforma hace cuando una pieza desaparece y cuando reaparece.
 *
 * <p>El gancho {@link #restorePlatform()} devuelve la plataforma a su estado normal al terminar CADA escenario, pase lo que
 * pase en el, asi el siguiente no hereda un servicio caido.</p>
 */
public class PlatformSteps {

    private static final String GYM_CRM = "gym-crm";
    private static final String WORKLOAD = "trainer-workload-service";
    private static final Duration SERVICE_STARTUP = Duration.ofSeconds(150);

    private final IntegrationWorld world;

    public PlatformSteps(IntegrationWorld world) {
        this.world = world;
    }

    @After
    public void restorePlatform() {
        world.platform().restore();
    }

    // ---- caidas ----

    @Given("the workload service is down")
    public void workloadIsDown() {
        world.platform().workload().stop();
    }

    @Given("the broker is down")
    public void brokerIsDown() {
        world.platform().broker().stop();
    }

    @Given("the database of the workload service is down")
    public void databaseIsDown() {
        world.platform().mongo().stop();
    }

    // ---- vueltas ----

    @When("the workload service comes back")
    public void workloadComesBack() {
        startAndAwait(world.platform().workload());
    }

    @When("the broker comes back")
    public void brokerComesBack() {
        startAndAwait(world.platform().broker());
    }

    /** La base vuelve SIN datos (es un servidor nuevo en el mismo puerto): lo que se probo es que el servicio la reencuentra. */
    @When("the database comes back")
    public void databaseComesBack() {
        world.platform().mongo().restart();
    }

    /** Un corte y vuelta del broker: los avisos que estaban en la cola tienen que sobrevivir, estan en disco. */
    @When("the broker restarts")
    public void brokerRestarts() {
        ServiceProcess broker = world.platform().broker();
        broker.stop();
        startAndAwait(broker);
    }

    @When("the workload service restarts")
    public void workloadRestarts() {
        ServiceProcess workload = world.platform().workload();
        workload.stop();
        startAndAwait(workload);
    }

    // ---- salud ----

    @When("someone checks the health of {string}")
    public void checksHealth(String service) {
        world.respondedWith(http(service).get("/actuator/health").send());
    }

    /** La salud sigue a la realidad: cae cuando falta una pieza de la que depende el servicio y vuelve cuando reaparece. */
    @Then("the health of {string} eventually is {word}")
    public void healthEventuallyIs(String service, String status) {
        Eventually.soon(() -> {
            ApiResponse response = http(service).get("/actuator/health").send();
            assertThat(response.<String>json("$.status")).as("salud de %s: %s", service, response).isEqualTo(status);
        });
    }

    // ---- escalado ----

    @Given("a second instance of the workload service is running")
    public void secondInstanceIsRunning() {
        world.platform().startSecondWorkload();
    }

    // ---- interno ----

    private ApiClient http(String service) {
        return switch (service) {
            case GYM_CRM -> world.platform().gymHttp();
            case WORKLOAD -> world.platform().workloadHttp();
            default -> throw new IllegalArgumentException("Servicio sin API HTTP en el feature: " + service);
        };
    }

    private static void startAndAwait(ServiceProcess process) {
        process.start();
        process.awaitUp(SERVICE_STARTUP);
    }
}
