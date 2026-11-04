package com.gymcrm.workload.component.steps;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.gymcrm.testsupport.queue.DeadLetterContext;
import com.gymcrm.workload.component.support.Notices;
import com.gymcrm.workload.component.support.ScenarioWorld;
import com.gymcrm.workload.component.support.Trainer;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * La puerta de entrada de los avisos: la cola de ActiveMQ. Aca el test hace de gym-crm (publica avisos validos, rotos o
 * con un campo de menos) y de operador (mira la cola de mensajes muertos). Que paso con las horas se verifica despues,
 * por la API de consulta, como lo haria cualquier cliente.
 *
 * <p><b>Como se sabe que un aviso ya se proceso.</b> El consumo es asincrono. Los pasos que publican esperan a que la
 * cola quede vacia: un mensaje sigue en la cola (aunque ya lo tenga un consumidor) hasta que se confirma, y se confirma
 * recien cuando el servicio termino de aplicarlo. Asi el paso siguiente ve el resultado final, sin pausas fijas.</p>
 */
public class ConsumerSteps {

    private static final String QUEUE = ScenarioWorld.UPDATES_QUEUE;
    private static final String TYPE = "_type";
    private static final String WORKLOAD_TYPE = "workloadUpdate";
    private static final String GROUP_ID = "JMSXGroupID";
    private static final String NO_TYPE = "none";
    // Alcanza para los reintentos mas largos (6 con esperas de hasta 1 s y 0,5 s para encontrar a Mongo en cada uno).
    private static final Duration PROCESSING_TIMEOUT = Duration.ofSeconds(40);
    private static final Duration POLL = Duration.ofMillis(100);

    private final ScenarioWorld world;

    public ConsumerSteps(ScenarioWorld world) {
        this.world = world;
    }

    // ---- avisos validos ----

    @When("gym-crm announces that {string} trained for {int} minutes on {string}")
    public void announcesTraining(String trainer, int minutes, String date) {
        publishNotice(Notices.notice(world.trainer(trainer), true, date, minutes, "ADD"));
        awaitProcessed();
    }

    @When("gym-crm announces that the training of {string} lasting {int} minutes on {string} was cancelled")
    public void announcesCancellation(String trainer, int minutes, String date) {
        publishNotice(Notices.notice(world.trainer(trainer), true, date, minutes, "DELETE"));
        awaitProcessed();
    }

    /** Cada aviso trae los datos vigentes del trainer: aca cambian su nombre y si esta activo. El username sigue siendo el mismo. */
    @When("gym-crm announces that {string}, now called {string} and {word}, trained for {int} minutes on {string}")
    public void announcesTrainingWithNewData(String trainer, String newName, String status, int minutes, String date) {
        Trainer known = world.trainer(trainer);
        Trainer renamed = new Trainer(known.username(), newName.split(" ")[0], world.trainer(newName).lastName());
        publishNotice(Notices.notice(renamed, "active".equals(status), date, minutes, "ADD"));
        awaitProcessed();
    }

    /** Publica y NO espera: para los escenarios en que el servicio no puede procesarlo todavia (la base esta caida). */
    @When("gym-crm leaves an announcement that {string} trained for {int} minutes on {string}")
    public void leavesAnnouncement(String trainer, int minutes, String date) {
        publishNotice(Notices.notice(world.trainer(trainer), true, date, minutes, "ADD"));
    }

    /** Los avisos de un trainer salen en el orden de la tabla: el orden importa (un DELETE antes de su ADD no resta nada). */
    @When("gym-crm announces for {string}, in order:")
    public void announcesInOrder(String trainer, DataTable table) {
        for (Map<String, String> row : table.asMaps()) {
            publishNotice(Notices.notice(world.trainer(trainer), true, row.get("date"),
                    Integer.parseInt(row.get("minutes")), row.get("action")));
        }
        awaitProcessed();
    }

    /** Un aviso a cada trainer por turno (a, b, c, a, b, c...): los consumidores trabajan a la vez y cada total tiene que salir exacto. */
    @When("gym-crm announces {int} trainings of {int} minutes on {string} for each of {string}")
    public void announcesForEach(int rounds, int minutes, String date, String trainers) {
        List<Trainer> people = Arrays.stream(trainers.split(",")).map(String::trim).map(world::trainer).toList();
        for (int round = 0; round < rounds; round++) {
            for (Trainer person : people) {
                publishNotice(Notices.notice(person, true, date, minutes, "ADD"));
            }
        }
        awaitProcessed();
    }

    // ---- avisos que no sirven ----

    @When("gym-crm sends an announcement for {string} without the field {string}")
    public void sendsWithoutField(String trainer, String field) {
        ObjectNode notice = Notices.notice(world.trainer(trainer), true, "2026-10-16", 60, "ADD");
        publish(WORKLOAD_TYPE, world.trainer(trainer).username(), Notices.toJson(Notices.without(notice, field)));
        awaitProcessed();
    }

    /** El valor viaja como numero si es un entero, como null/booleano si lo dice, y como texto en cualquier otro caso (ver {@link Notices#withValue}). */
    @When("gym-crm sends an announcement for {string} with the field {string} set to {string}")
    public void sendsWithFieldSet(String trainer, String field, String value) {
        ObjectNode notice = Notices.notice(world.trainer(trainer), true, "2026-10-16", 60, "ADD");
        publish(WORKLOAD_TYPE, world.trainer(trainer).username(), Notices.toJson(Notices.withValue(notice, field, value)));
        awaitProcessed();
    }

    /** Un mensaje que no es un aviso: con el tipo que se diga (o {@code none} para ninguno) y el texto que se diga, sea o no JSON. */
    @When("gym-crm sends a message of type {string} with the text {string}")
    public void sendsRawMessage(String type, String text) {
        publish(NO_TYPE.equals(type) ? null : type, world.scenarioId(), text);
        awaitProcessed();
    }

    // ---- lo que quedo en la cola ----

    /** Un mensaje sigue en la cola hasta que el servicio lo confirma: cola vacia = todo lo publicado ya se proceso. */
    @Then("the announcements have been processed")
    public void announcementsHaveBeenProcessed() {
        awaitProcessed();
    }

    // Los demas pasos de la DLQ (cuantos, motivo, texto conservado, cola de origen) son comunes: DeadLetterSteps, de test-support.
    @Then("the dead letter message is about {string}")
    public void deadLetterIsAbout(String trainer) {
        assertThat(world.deadLetters().latest().body()).contains(world.trainer(trainer).username());
    }

    // ---- interno ----

    private void publishNotice(ObjectNode notice) {
        publish(WORKLOAD_TYPE, notice.get("trainerUsername").asText(), Notices.toJson(notice));
    }

    /** Publica como gym-crm: texto, tipo logico y grupo (un trainer = un grupo), mas el id del escenario para reconocerlo. */
    private void publish(String type, String group, String body) {
        Map<String, String> properties = new LinkedHashMap<>();
        if (type != null) {
            properties.put(TYPE, type);
        }
        properties.put(GROUP_ID, group);
        properties.put(DeadLetterContext.OWNER_PROPERTY, world.scenarioId());
        world.queue().publish(QUEUE, body, properties);
    }

    private void awaitProcessed() {
        await().atMost(PROCESSING_TIMEOUT).pollInterval(POLL).pollInSameThread().ignoreExceptions()
                .untilAsserted(() -> assertThat(world.queue().depth(QUEUE))
                        .as("avisos que siguen en la cola %s", QUEUE).isZero());
    }
}
