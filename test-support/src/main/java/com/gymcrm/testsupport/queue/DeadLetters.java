package com.gymcrm.testsupport.queue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.awaitility.Awaitility.await;

/**
 * Lo que llego a una cola de mensajes muertos, visto por UN escenario. La cola es de toda la corrida: mientras un escenario
 * espera sus mensajes pueden pasar por ahi los de otros, asi que cada mensaje se reconoce por una propiedad que el escenario
 * puso al publicarlo (por ejemplo el id de su transaccion), y cada escenario mira solo los suyos.
 *
 * <p>Leer de una cola saca los mensajes de ella: por eso se van acumulando aca, y un escenario puede preguntar varias
 * veces ("hay 1", "ahora hay 2") sin perder ninguno.</p>
 *
 * <p>Un mensaje llega a la DLQ DESPUES de los reintentos del servicio, asi que quien pregunta espera (con tope) en vez de
 * mirar una sola vez: {@link #awaitAtLeast(int)} y {@link #latest()}.</p>
 */
public final class DeadLetters {

    private static final Duration POLL = Duration.ofMillis(100);

    private final QueueProbe probe;
    private final String queue;
    private final String ownerProperty;
    private final String ownerValue;
    private final Duration patience;
    private final List<QueueMessage> seen = new ArrayList<>();

    /**
     * @param ownerProperty propiedad del mensaje que identifica al escenario que lo origino
     * @param ownerValue    el valor que le puso ESTE escenario
     * @param patience      cuanto se espera, como maximo, a que lleguen los mensajes (alcanza para los reintentos mas largos
     *                      del servicio antes de mandar un mensaje a la DLQ)
     */
    public DeadLetters(QueueProbe probe, String queue, String ownerProperty, String ownerValue, Duration patience) {
        this.probe = probe;
        this.queue = queue;
        this.ownerProperty = ownerProperty;
        this.ownerValue = ownerValue;
        this.patience = patience;
    }

    /** Nombre de la cola vigilada (para los mensajes de los tests). */
    public String queue() {
        return queue;
    }

    /** Retira de la cola lo que haya, lo suma a lo ya visto y devuelve lo de ESTE escenario, en orden de llegada. */
    public List<QueueMessage> mine() {
        seen.addAll(probe.drain(queue));
        return seen.stream().filter(message -> ownerValue.equals(message.property(ownerProperty))).toList();
    }

    /** Espera (hasta {@code patience}) a que haya al menos {@code count} mensajes de este escenario; si no llegan, el test falla. */
    public void awaitAtLeast(int count) {
        // pollInSameThread: los pasos de Spring usan beans de escenario que solo viven en el hilo del escenario.
        await().alias("mensajes de este escenario en " + queue).atMost(patience).pollInterval(POLL).pollInSameThread()
                .ignoreExceptions().until(() -> mine().size() >= count);
    }

    /** El ultimo mensaje de este escenario en la cola; lo espera si todavia no llego. */
    public QueueMessage latest() {
        awaitAtLeast(1);
        List<QueueMessage> mine = mine();
        return mine.get(mine.size() - 1);
    }
}
