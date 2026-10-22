package com.gymcrm.workload.messaging;

import org.apache.activemq.command.ActiveMQTextMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.jms.core.MessagePostProcessor;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class DeadLetterPublisherTest {

    private static final String DLQ = "DLQ.trainer-workload.updates";

    private final JmsTemplate template = mock(JmsTemplate.class);
    private final DeadLetterPublisher publisher = new DeadLetterPublisher(template, DLQ, "trainer-workload.updates");

    private ActiveMQTextMessage published(InboundWorkloadMessage.Invalid invalid, String originalId, String expectedBody)
            throws Exception {
        publisher.publish(invalid, originalId);
        ArgumentCaptor<MessagePostProcessor> postProcessor = ArgumentCaptor.forClass(MessagePostProcessor.class);
        verify(template).convertAndSend(eq(DLQ), eq((Object) expectedBody), postProcessor.capture());
        ActiveMQTextMessage message = new ActiveMQTextMessage();
        postProcessor.getValue().postProcessMessage(message);
        return message;
    }

    @Test
    @DisplayName("manda el cuerpo ORIGINAL a la cola de mensajes muertos, sin tocarlo")
    void conservaElCuerpoOriginal() throws Exception {
        InboundWorkloadMessage.Invalid invalid = new InboundWorkloadMessage.Invalid("{roto", "por que", Map.of());

        published(invalid, "ID:1", "{roto");
    }

    @Test
    @DisplayName("agrega el motivo, la cola y el id de origen, y la hora en que se mando")
    void agregaLasPropiedadesDeDiagnostico() throws Exception {
        InboundWorkloadMessage.Invalid invalid = new InboundWorkloadMessage.Invalid("{roto", "falta trainingDuration",
                Map.of());

        ActiveMQTextMessage message = published(invalid, "ID:host-1:1:1:1:1", "{roto");

        assertThat(message.getStringProperty("dlqReason")).isEqualTo("falta trainingDuration");
        assertThat(message.getStringProperty("dlqOriginalQueue")).isEqualTo("trainer-workload.updates");
        assertThat(message.getStringProperty("dlqOriginalMessageId")).isEqualTo("ID:host-1:1:1:1:1");
        assertThat(Instant.parse(message.getStringProperty("dlqFailedAt"))).isBeforeOrEqualTo(Instant.now());
    }

    @Test
    @DisplayName("copia las propiedades del mensaje original (tipo, grupo, transactionId)")
    void copiaLasPropiedadesOriginales() throws Exception {
        InboundWorkloadMessage.Invalid invalid = new InboundWorkloadMessage.Invalid("x", "motivo",
                Map.of("_type", "workloadUpdate", "JMSXGroupID", "Carlos.Diaz", "transactionId", "tx-12345678"));

        ActiveMQTextMessage message = published(invalid, "ID:1", "x");

        assertThat(message.getStringProperty("_type")).isEqualTo("workloadUpdate");
        assertThat(message.getStringProperty("JMSXGroupID")).isEqualTo("Carlos.Diaz");
        assertThat(message.getStringProperty("transactionId")).isEqualTo("tx-12345678");
    }

    @Test
    @DisplayName("un mensaje sin cuerpo de texto se manda vacio, y sin id de origen no agrega esa propiedad")
    void sinCuerpoNiId() throws Exception {
        InboundWorkloadMessage.Invalid invalid = new InboundWorkloadMessage.Invalid(null, "no era texto", Map.of());

        ActiveMQTextMessage message = published(invalid, null, "");

        assertThat(message.propertyExists("dlqOriginalMessageId")).isFalse();
        assertThat(message.getStringProperty("dlqReason")).isEqualTo("no era texto");
    }

    @Test
    @DisplayName("si no se puede publicar en la DLQ la excepcion sale: el original no se confirma y se reintenta")
    void siFallaLaDlq_laExcepcionSale() {
        doThrow(new org.springframework.jms.UncategorizedJmsException("broker caido")).when(template)
                .convertAndSend(eq(DLQ), any(Object.class), any(MessagePostProcessor.class));

        assertThatThrownBy(() -> publisher.publish(new InboundWorkloadMessage.Invalid("x", "m", Map.of()), "ID:1"))
                .isInstanceOf(org.springframework.jms.JmsException.class);
    }
}
