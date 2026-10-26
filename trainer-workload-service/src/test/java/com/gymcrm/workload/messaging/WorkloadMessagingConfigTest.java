package com.gymcrm.workload.messaging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gymcrm.workload.dto.WorkloadUpdateRequest;
import jakarta.validation.Validation;
import org.apache.activemq.ActiveMQConnectionFactory;
import org.apache.activemq.RedeliveryPolicy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** La configuracion propia del consumo, pieza por pieza y sin arrancar un contexto ni un broker. */
class WorkloadMessagingConfigTest {

    private static final ObjectMapper MAPPER = Jackson2ObjectMapperBuilder.json().build();

    private final WorkloadMessagingConfig config = new WorkloadMessagingConfig();

    private Logger configLogger;
    private ListAppender<ILoggingEvent> logs;

    @BeforeEach
    void captureLogs() {
        configLogger = (Logger) LoggerFactory.getLogger(WorkloadMessagingConfig.class);
        logs = new ListAppender<>();
        logs.start();
        configLogger.addAppender(logs);
        configLogger.setLevel(Level.DEBUG);
    }

    @AfterEach
    void releaseLogs() {
        configLogger.detachAppender(logs);
        configLogger.setLevel(null);
    }

    @Test
    @DisplayName("el customizer fija la politica de reentrega (reintentos, espera creciente y tope) y el prefetch")
    void customizer_fijaLaPoliticaDeReentregaYElPrefetch() {
        WorkloadMessagingProperties properties = new WorkloadMessagingProperties("q", "DLQ.q", 3, 7,
                new WorkloadMessagingProperties.Redelivery(4, Duration.ofMillis(250), 3.0, Duration.ofSeconds(20)));
        ActiveMQConnectionFactory factory = new ActiveMQConnectionFactory("tcp://broker:61616");

        config.workloadConnectionFactoryCustomizer(properties).customize(factory);

        RedeliveryPolicy policy = factory.getRedeliveryPolicy();
        assertThat(policy.getMaximumRedeliveries()).isEqualTo(4);
        assertThat(policy.getInitialRedeliveryDelay()).isEqualTo(250);
        assertThat(policy.getRedeliveryDelay()).isEqualTo(250);
        assertThat(policy.isUseExponentialBackOff()).isTrue();
        assertThat(policy.getBackOffMultiplier()).isEqualTo(3.0);
        assertThat(policy.getMaximumRedeliveryDelay()).isEqualTo(20_000);
        assertThat(factory.getPrefetchPolicy().getQueuePrefetch()).isEqualTo(7);
    }

    @Test
    @DisplayName("el convertidor asocia el identificador logico workloadUpdate a la clase del microservicio")
    void convertidor_asociaElTipoLogico() throws Exception {
        WorkloadMessageConverter converter = config.workloadMessageConverter(MAPPER,
                Validation.buildDefaultValidatorFactory().getValidator());
        org.apache.activemq.command.ActiveMQTextMessage message = new org.apache.activemq.command.ActiveMQTextMessage();
        message.setStringProperty("_type", "workloadUpdate");
        message.setText("""
                {"trainerUsername":"A.B","trainerFirstName":"A","trainerLastName":"B","isActive":true,
                 "trainingDate":"2026-10-16","trainingDuration":10,"actionType":"ADD"}""");

        Object result = converter.fromMessage(message);

        assertThat(result).isInstanceOfSatisfying(InboundWorkloadMessage.Valid.class,
                valid -> assertThat(valid.request()).isInstanceOf(WorkloadUpdateRequest.class));
    }

    @Test
    @DisplayName("la publicacion en la DLQ usa mensajes persistentes y la cola de mensajes muertos configurada")
    void publicadorDeDlq_usaLaDlqConfigurada() {
        WorkloadMessagingProperties properties = new WorkloadMessagingProperties("q", "DLQ.q", 1, 1,
                new WorkloadMessagingProperties.Redelivery(1, Duration.ZERO, 1, Duration.ZERO));

        DeadLetterPublisher publisher = config.deadLetterPublisher(
                new org.springframework.jms.connection.CachingConnectionFactory(
                        new ActiveMQConnectionFactory("tcp://broker:61616")), properties);

        assertThat(publisher).extracting("deadLetterQueue").isEqualTo("DLQ.q");
        assertThat(publisher).extracting("originalQueue").isEqualTo("q");
        assertThat(publisher).extracting("jmsTemplate.deliveryMode")
                .isEqualTo(jakarta.jms.DeliveryMode.PERSISTENT);
    }

    @Test
    @DisplayName("el log de un fallo al procesar nombra el TIPO de la causa, no el mensaje de la excepcion (puede traer datos)")
    void logDelFallo_noFiltraElMensajeDeLaExcepcion() {
        Throwable failure = new RuntimeException("envoltorio",
                new DuplicateKeyException("E11000 duplicate key error collection: workload.trainer_training_summaries "
                        + "dup key: { _id: \"Carlos.Diaz\" }"));

        WorkloadMessagingConfig.logProcessingFailure(failure);

        assertThat(logs.list).filteredOn(event -> event.getLevel() == Level.WARN).singleElement().satisfies(event -> {
            assertThat(event.getFormattedMessage()).contains("DuplicateKeyException");
            assertThat(event.getFormattedMessage()).doesNotContain("Carlos.Diaz").doesNotContain("E11000");
        });
        assertThat(logs.list).filteredOn(event -> event.getLevel() == Level.DEBUG).hasSize(1);
    }
}
