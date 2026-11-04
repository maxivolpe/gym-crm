package com.gymcrm.testsupport.queue;

import java.util.Map;

/**
 * Un mensaje de texto de una cola, reducido a lo que un test mira: el cuerpo (JSON) y sus propiedades de cabecera
 * ({@code _type}, {@code JMSXGroupID}, {@code transactionId}, {@code dlqReason}...). Al leer, ademas, trae el
 * {@code JMSMessageID} que le puso el broker.
 */
public record QueueMessage(String body, Map<String, String> properties) {

    public static final String MESSAGE_ID = "JMSMessageID";

    /** Valor de una propiedad, o {@code null} si el mensaje no la trae. */
    public String property(String name) {
        return properties.get(name);
    }
}
