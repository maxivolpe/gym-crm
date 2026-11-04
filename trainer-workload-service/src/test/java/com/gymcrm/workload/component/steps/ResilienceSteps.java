package com.gymcrm.workload.component.steps;

import com.gymcrm.testsupport.broker.EmbeddedTestBroker;
import com.gymcrm.testsupport.mongo.EmbeddedTestMongo;
import com.gymcrm.workload.component.support.ScenarioWorld;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.time.Duration;

import static org.awaitility.Awaitility.await;

/**
 * Las dos dependencias del servicio, caidas y recuperadas: la base de datos (MongoDB) y el broker de mensajeria. Son
 * servidores reales dentro de la JVM del test que se apagan y se vuelven a encender en el MISMO puerto, asi que el servicio
 * los ve caer y volver como lo veria en produccion, sin reiniciarlo.
 */
public class ResilienceSteps {

    // El driver de Mongo y el contenedor JMS vuelven a conectarse solos, pero no al instante.
    private static final Duration RECOVERY_TIMEOUT = Duration.ofSeconds(40);

    private final ScenarioWorld world;
    private final EmbeddedTestMongo mongo;
    private final EmbeddedTestBroker broker;

    public ResilienceSteps(ScenarioWorld world, EmbeddedTestMongo mongo, EmbeddedTestBroker broker) {
        this.world = world;
        this.mongo = mongo;
        this.broker = broker;
    }

    /** La base y el broker son de toda la JVM: pase lo que pase en el escenario, el siguiente los encuentra sanos. */
    @After
    public void leaveDependenciesHealthy() {
        mongo.restart();
        broker.restart();
    }

    @Given("the database is down")
    public void databaseIsDown() {
        mongo.stop();
    }

    @When("the database comes back")
    public void databaseComesBack() {
        mongo.restart();
    }

    @Given("the message broker is down")
    public void brokerIsDown() {
        broker.stop();
    }

    @When("the message broker comes back")
    public void brokerComesBack() {
        broker.restart();
    }

    /** {@code /actuator/health} resume la salud de la base y del broker: se espera a que el servicio se de cuenta (o se recupere). */
    @Then("the health of the service becomes {word}")
    public void healthBecomes(String status) {
        await().atMost(RECOVERY_TIMEOUT).pollInterval(Duration.ofMillis(300)).pollInSameThread().ignoreExceptions().until(() -> {
            world.respondedWith(world.http().get("/actuator/health").send());
            return status.equals(world.response().<String>json("$.status"));
        });
    }
}
