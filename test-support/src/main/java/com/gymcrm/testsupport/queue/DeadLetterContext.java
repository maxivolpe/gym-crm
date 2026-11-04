package com.gymcrm.testsupport.queue;

/**
 * Lo que los pasos de la cola de mensajes muertos ({@link DeadLetterSteps}) necesitan saber del escenario en curso: la
 * cola vigilada y como reconocer los mensajes propios. Lo implementa el "mundo del escenario" de cada modulo que prueba
 * una DLQ (el componente trainer-workload-service y la plataforma entera).
 */
public interface DeadLetterContext {

    /** Propiedad con la que el escenario marca lo que publica, y que viaja con el mensaje hasta la DLQ. */
    String OWNER_PROPERTY = "transactionId";

    DeadLetters deadLetters();
}
