package com.gymcrm.workload.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jms.core.JmsTemplate;

import java.time.Instant;
import java.util.Map;

/**
 * Manda un mensaje que no se puede procesar a la cola de mensajes muertos (DLQ), con el motivo, para que alguien lo
 * revise sin que trabe la cola principal ni se pierda.
 *
 * <p>El mensaje conserva su cuerpo original TAL CUAL (para poder corregirlo y reenviarlo) y suma propiedades que dicen
 * de donde vino y por que esta ahi. Si publicar en la DLQ falla (p. ej. el broker se cayo justo ahora), la excepcion
 * sale: el mensaje original no se confirma, el broker lo reentrega y se vuelve a intentar. Nunca se descarta un
 * mensaje por no poder guardarlo en la DLQ.</p>
 */
public class DeadLetterPublisher {

    /** Por que el mensaje esta en la DLQ. */
    static final String REASON_PROPERTY = "dlqReason";
    /** Cola de la que venia. */
    static final String ORIGINAL_QUEUE_PROPERTY = "dlqOriginalQueue";
    /** {@code JMSMessageID} que tenia en la cola de origen. */
    static final String ORIGINAL_MESSAGE_ID_PROPERTY = "dlqOriginalMessageId";
    /** Cuando se mando a la DLQ (ISO-8601). */
    static final String FAILED_AT_PROPERTY = "dlqFailedAt";

    private static final Logger log = LoggerFactory.getLogger(DeadLetterPublisher.class);

    private final JmsTemplate jmsTemplate;
    private final String deadLetterQueue;
    private final String originalQueue;

    public DeadLetterPublisher(JmsTemplate jmsTemplate, String deadLetterQueue, String originalQueue) {
        this.jmsTemplate = jmsTemplate;
        this.deadLetterQueue = deadLetterQueue;
        this.originalQueue = originalQueue;
    }

    public void publish(InboundWorkloadMessage.Invalid invalid, String originalMessageId) {
        // Con la plantilla por defecto (SimpleMessageConverter) un String sale como TextMessage, sin tocar su contenido.
        jmsTemplate.convertAndSend(deadLetterQueue, invalid.rawBody() == null ? "" : invalid.rawBody(), message -> {
            for (Map.Entry<String, String> property : invalid.properties().entrySet()) {
                message.setStringProperty(property.getKey(), property.getValue());
            }
            message.setStringProperty(REASON_PROPERTY, invalid.reason());
            message.setStringProperty(ORIGINAL_QUEUE_PROPERTY, originalQueue);
            if (originalMessageId != null) {
                message.setStringProperty(ORIGINAL_MESSAGE_ID_PROPERTY, originalMessageId);
            }
            message.setStringProperty(FAILED_AT_PROPERTY, Instant.now().toString());
            return message;
        });
        log.warn("Mensaje invalido enviado a la cola de mensajes muertos {} (id original={}): {}", deadLetterQueue,
                originalMessageId, invalid.reason());
    }

}
