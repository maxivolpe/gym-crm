package com.gymcrm.component.steps;

import com.gymcrm.component.support.ScenarioWorld;
import com.gymcrm.testsupport.broker.EmbeddedTestBroker;
import com.gymcrm.testsupport.queue.QueueMessage;
import com.jayway.jsonpath.JsonPath;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * El vecino de gym-crm visto desde el otro lado de la cola: cada training agendado o borrado deja avisos en
 * {@code trainer-workload.updates} para el microservicio de horas, y aca se leen (el test hace de consumidor) y se
 * verifican. Tambien controla el broker: caido, o tan lento que no confirma a tiempo.
 *
 * <p>Los avisos se retiran de la cola al leerlos y se van acumulando, asi que un escenario puede preguntar varias veces
 * ("hay 1", se agenda otro, "ahora hay 2") sin que se pierda ninguno. Como la cola es compartida por todos los
 * escenarios, cada uno mira solo los de SU trainer, que es unico.</p>
 */
public class WorkloadMessagingSteps {

    private static final String QUEUE = "trainer-workload.updates";
    private static final String GROUP_ID = "JMSXGroupID";
    // Mas que el send-timeout con el que arranca el contexto (2 s): el broker "lento" no alcanza a confirmar.
    private static final Duration SLOW_BROKER = Duration.ofSeconds(4);

    private final ScenarioWorld world;
    private final EmbeddedTestBroker broker;
    private final List<QueueMessage> seen = new ArrayList<>();

    public WorkloadMessagingSteps(ScenarioWorld world, EmbeddedTestBroker broker) {
        this.world = world;
        this.broker = broker;
    }

    /** El broker es de toda la JVM: pase lo que pase en el escenario, el siguiente lo encuentra sano. */
    @After
    public void leaveBrokerHealthy() {
        broker.delaySends(Duration.ZERO);
        broker.restart();
    }

    // ---- el estado del broker ----

    @Given("the message broker is down")
    public void brokerIsDown() {
        broker.stop();
    }

    @When("the message broker comes back")
    public void brokerComesBack() {
        broker.restart();
    }

    @Given("the message broker is too slow to confirm messages")
    public void brokerIsSlow() {
        broker.delaySends(SLOW_BROKER);
    }

    // ---- lo publicado ----

    @Then("{int} workload message(s) is/are published for {string}")
    public void messagesPublished(int count, String trainer) {
        assertThat(publishedFor(trainer)).as("avisos publicados para %s", trainer).hasSize(count);
    }

    /** Compara, en orden, SOLO las columnas de la tabla contra los campos del JSON de cada aviso. */
    @Then("the workload messages published for {string} are, in order:")
    public void messagesAreInOrder(String trainer, DataTable expected) {
        List<QueueMessage> published = publishedFor(trainer);
        List<Map<String, String>> rows = expected.asMaps();
        assertThat(published).as("avisos publicados para %s", trainer).hasSize(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            for (Map.Entry<String, String> column : rows.get(i).entrySet()) {
                Object actual = JsonPath.read(published.get(i).body(), "$." + column.getKey());
                assertThat(String.valueOf(actual)).as("aviso %d, campo %s", i + 1, column.getKey())
                        .isEqualTo(column.getValue());
            }
        }
    }

    @Then("the workload messages published for {string} have the type {string}")
    public void messagesHaveType(String trainer, String type) {
        assertThat(publishedFor(trainer)).isNotEmpty()
                .allSatisfy(message -> assertThat(message.property("_type")).isEqualTo(type));
    }

    /** El grupo de mensajes es lo que mantiene en orden (en un solo consumidor) todos los avisos de un trainer. */
    @Then("the workload messages published for {string} are grouped by that trainer")
    public void messagesAreGrouped(String trainer) {
        assertThat(publishedFor(trainer)).isNotEmpty().allSatisfy(
                message -> assertThat(message.property(GROUP_ID)).isEqualTo(world.account(trainer).username()));
    }

    @Then("the workload message published for {string} carries the transaction id of the response")
    public void messageCarriesTransactionId(String trainer) {
        String transactionId = world.response().header("X-Transaction-Id").orElseThrow();
        assertThat(publishedFor(trainer)).hasSize(1).first()
                .satisfies(message -> assertThat(message.property("transactionId")).isEqualTo(transactionId));
    }

    // ---- interno ----

    /** Retira de la cola lo que haya, lo suma a lo ya visto y devuelve (en orden) lo que le toca a ese trainer. */
    private List<QueueMessage> publishedFor(String trainer) {
        seen.addAll(world.queue().drain(QUEUE));
        String username = world.usernameOf(trainer);
        return seen.stream().filter(message -> username.equals(message.property(GROUP_ID))).toList();
    }
}
