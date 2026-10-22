package com.gymcrm.integration.workload;

import jakarta.jms.JMSSecurityException;
import jakarta.jms.ResourceAllocationException;
import org.apache.activemq.command.ActiveMQTextMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.MDC;
import org.springframework.jms.JmsException;
import org.springframework.jms.JmsSecurityException;
import org.springframework.jms.UncategorizedJmsException;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.jms.core.MessagePostProcessor;
import org.springframework.jms.support.converter.MessageConversionException;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * La logica propia del cliente, con un JmsTemplate de mentira: a donde publica, que propiedades le pone al mensaje y
 * como traduce cada falla. (Lo que de verdad llega a un broker lo prueba JmsTrainerWorkloadClientBrokerTest.)
 */
class JmsTrainerWorkloadClientTest {

    private static final String QUEUE = "trainer-workload.updates";
    private static final WorkloadNotice NOTICE = new WorkloadNotice("Carlos.Diaz", "Carlos", "Diaz", true,
            LocalDate.of(2026, 10, 16), 45, WorkloadAction.ADD);

    private final JmsTemplate template = mock(JmsTemplate.class);
    private final JmsTrainerWorkloadClient client = new JmsTrainerWorkloadClient(template, QUEUE);

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    /** El JmsTemplate falso falla; {@code reachingSend} dice si antes llega a invocar el post-procesador (= ya iba a enviar). */
    private void failWith(JmsException failure, boolean reachingSend) {
        doAnswer(invocation -> {
            if (reachingSend) {
                MessagePostProcessor postProcessor = invocation.getArgument(2);
                postProcessor.postProcessMessage(new ActiveMQTextMessage());
            }
            throw failure;
        }).when(template).convertAndSend(eq(QUEUE), any(Object.class), any(MessagePostProcessor.class));
    }

    // ---- lo que publica -------------------------------------------------------------------------------------

    @Test
    @DisplayName("publica en la cola configurada un WorkloadMessage armado con los datos del aviso")
    void publica_enLaColaConElContenidoDelAviso() {
        client.send(NOTICE);

        ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
        verify(template).convertAndSend(eq(QUEUE), payload.capture(), any(MessagePostProcessor.class));
        assertThat(payload.getValue()).isEqualTo(WorkloadMessage.from(NOTICE));
    }

    @Test
    @DisplayName("agrupa por trainer (JMSXGroupID) y propaga el transactionId")
    void publica_conGrupoYTransactionId() throws Exception {
        MDC.put("transactionId", "tx-77");
        client.send(NOTICE);

        ArgumentCaptor<MessagePostProcessor> postProcessor = ArgumentCaptor.forClass(MessagePostProcessor.class);
        verify(template).convertAndSend(eq(QUEUE), any(Object.class), postProcessor.capture());
        ActiveMQTextMessage message = new ActiveMQTextMessage();
        postProcessor.getValue().postProcessMessage(message);

        assertThat(message.getStringProperty("JMSXGroupID")).isEqualTo("Carlos.Diaz");
        assertThat(message.getStringProperty("transactionId")).isEqualTo("tx-77");
    }

    @Test
    @DisplayName("sin transactionId en el contexto no agrega la propiedad")
    void publica_sinTransactionId() throws Exception {
        client.send(NOTICE);

        ArgumentCaptor<MessagePostProcessor> postProcessor = ArgumentCaptor.forClass(MessagePostProcessor.class);
        verify(template).convertAndSend(eq(QUEUE), any(Object.class), postProcessor.capture());
        ActiveMQTextMessage message = new ActiveMQTextMessage();
        postProcessor.getValue().postProcessMessage(message);

        assertThat(message.propertyExists("transactionId")).isFalse();
        assertThat(message.getStringProperty("JMSXGroupID")).isEqualTo("Carlos.Diaz");
    }

    @Test
    @DisplayName("un aviso inverso viaja con el MISMO grupo que el original: se procesan en orden")
    void inverso_viajaEnElMismoGrupo() throws Exception {
        client.send(NOTICE.inverse());

        ArgumentCaptor<MessagePostProcessor> postProcessor = ArgumentCaptor.forClass(MessagePostProcessor.class);
        verify(template).convertAndSend(eq(QUEUE), any(Object.class), postProcessor.capture());
        ActiveMQTextMessage message = new ActiveMQTextMessage();
        postProcessor.getValue().postProcessMessage(message);

        assertThat(message.getStringProperty("JMSXGroupID")).isEqualTo(NOTICE.trainerUsername());
    }

    // ---- como traduce las fallas -------------------------------------------------------------------------------

    @Test
    @DisplayName("si falla antes de empezar a enviar (no hubo conexion, sesion o productor) es 'no disponible'")
    void falloAntesDeEnviar_noDisponible() {
        failWith(new UncategorizedJmsException("Could not connect to broker URL"), false);

        assertThatThrownBy(() -> client.send(NOTICE)).isInstanceOf(WorkloadUnavailableException.class)
                .hasMessageContaining("el aviso no se publico");
    }

    @Test
    @DisplayName("si falla YA enviando (sin confirmacion a tiempo, conexion cortada) es 'timeout': resultado desconocido")
    void falloEnviando_timeoutAmbiguo() {
        failWith(new UncategorizedJmsException("Send timed out"), true);

        assertThatThrownBy(() -> client.send(NOTICE)).isInstanceOf(WorkloadTimeoutException.class)
                .hasMessageContaining("no se sabe si quedo en la cola");
    }

    @Test
    @DisplayName("credenciales rechazadas por el broker es 'rechazado', se detecte antes o durante el envio")
    void credencialesRechazadas_rechazado() {
        for (boolean reachingSend : new boolean[]{false, true}) {
            failWith(new JmsSecurityException(new JMSSecurityException("User name [gymcrm] or password is invalid.")),
                    reachingSend);

            assertThatThrownBy(() -> client.send(NOTICE)).isInstanceOf(WorkloadRejectedException.class);
        }
    }

    @Test
    @DisplayName("un broker sin recursos (rechazo durante el envio) es 'no disponible': el aviso no se guardo")
    void brokerSinRecursos_noDisponible() {
        failWith(new UncategorizedJmsException(new ResourceAllocationException("Usage Manager Memory Limit reached")),
                true);

        assertThatThrownBy(() -> client.send(NOTICE)).isInstanceOf(WorkloadUnavailableException.class);
    }

    @Test
    @DisplayName("un aviso que no se puede convertir a JSON es 'rechazado' y no se envia")
    void noSePuedeConvertir_rechazado() {
        failWith(new MessageConversionException("no se puede serializar"), false);

        assertThatThrownBy(() -> client.send(NOTICE)).isInstanceOf(WorkloadRejectedException.class)
                .hasMessageContaining("JSON");
    }

    @Test
    @DisplayName("la excepcion original queda como causa, para poder diagnosticar")
    void conservaLaCausaOriginal() {
        UncategorizedJmsException original = new UncategorizedJmsException("detalle del broker");
        failWith(original, true);

        assertThatThrownBy(() -> client.send(NOTICE)).hasCause(original);
    }

    @Test
    @DisplayName("si publica bien no lanza nada")
    void publicaBien_noLanza() {
        assertThatCode(() -> client.send(NOTICE)).doesNotThrowAnyException();
    }
}
