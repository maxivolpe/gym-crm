package com.gymcrm.testsupport.queue;

import io.cucumber.java.en.Then;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Los pasos que miran la cola de mensajes muertos (DLQ), escritos una sola vez para los modulos que la prueban: cuantos
 * mensajes de ESTE escenario hay, que dice el motivo, que se conservo del mensaje original y de que cola vino.
 *
 * <p>Viven junto a {@link DeadLetters} y NO en el paquete de pasos genericos: gym-crm no tiene DLQ, y un modulo solo
 * incluye estos pasos si agrega este paquete a su {@code glue} y su mundo implementa {@link DeadLetterContext}.</p>
 */
public class DeadLetterSteps {

    private static final String REASON = "dlqReason";
    private static final String ORIGINAL_QUEUE = "dlqOriginalQueue";

    private final DeadLetterContext context;

    public DeadLetterSteps(DeadLetterContext context) {
        this.context = context;
    }

    @Then("{int} message(s) from this scenario is/are in the dead letter queue")
    public void deadLetterCount(int expected) {
        DeadLetters deadLetters = context.deadLetters();
        deadLetters.awaitAtLeast(expected);
        assertThat(deadLetters.mine()).as("mensajes de este escenario en %s", deadLetters.queue()).hasSize(expected);
    }

    @Then("the dead letter message says {string}")
    public void deadLetterSays(String text) {
        assertThat(context.deadLetters().latest().property(REASON)).as("motivo (" + REASON + ")").contains(text);
    }

    /** El motivo nombra los campos o el error de formato, nunca los valores recibidos: un valor podria ser un dato sensible. */
    @Then("the dead letter message does not mention {string}")
    public void deadLetterDoesNotMention(String text) {
        assertThat(context.deadLetters().latest().property(REASON)).as("motivo (" + REASON + ")").doesNotContain(text);
    }

    @Then("the dead letter message keeps the text {string}")
    public void deadLetterKeepsText(String text) {
        assertThat(context.deadLetters().latest().body()).isEqualTo(text);
    }

    @Then("the dead letter message came from the queue {string}")
    public void deadLetterCameFrom(String queue) {
        assertThat(context.deadLetters().latest().property(ORIGINAL_QUEUE)).isEqualTo(queue);
    }
}
