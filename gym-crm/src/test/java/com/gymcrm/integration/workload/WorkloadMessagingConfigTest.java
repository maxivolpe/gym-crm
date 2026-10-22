package com.gymcrm.integration.workload;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.jms.DeliveryMode;
import org.apache.activemq.ActiveMQConnectionFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.jms.connection.CachingConnectionFactory;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.jms.support.converter.MappingJackson2MessageConverter;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class WorkloadMessagingConfigTest {

    private static final ObjectMapper MAPPER = Jackson2ObjectMapperBuilder.json().build();
    private static final WorkloadMessagingProperties PROPERTIES =
            new WorkloadMessagingProperties("trainer-workload.updates", Duration.ofMillis(2500));

    private final WorkloadMessagingConfig config = new WorkloadMessagingConfig();

    @Test
    @DisplayName("el customizer fija el timeout de confirmacion y el de respuesta de conexion")
    void customizer_fijaLosTimeouts() {
        ActiveMQConnectionFactory factory = new ActiveMQConnectionFactory("tcp://broker:61616");

        config.workloadConnectionFactoryCustomizer(PROPERTIES).customize(factory);

        assertThat(factory.getSendTimeout()).isEqualTo(2500);
        assertThat(factory.getConnectResponseTimeout()).isEqualTo(2500);
    }

    @Test
    @DisplayName("el customizer limita tambien la conexion TCP y el saludo del protocolo de una URL tcp://")
    void customizer_agregaLosLimitesDeConexionALaUrl() {
        ActiveMQConnectionFactory factory = new ActiveMQConnectionFactory("tcp://broker:61616");

        config.workloadConnectionFactoryCustomizer(PROPERTIES).customize(factory);

        assertThat(factory.getBrokerURL())
                .isEqualTo("tcp://broker:61616?connectionTimeout=2500&negotiateTimeout=2500");
    }

    @Test
    @DisplayName("withConnectTimeouts conserva las opciones que la URL ya trae y agrega solo las que faltan")
    void withConnectTimeouts_respetaLoExistente() {
        assertThat(WorkloadMessagingConfig.withConnectTimeouts("tcp://b:61616?connectionTimeout=100", 900))
                .isEqualTo("tcp://b:61616?connectionTimeout=100&negotiateTimeout=900");
        assertThat(WorkloadMessagingConfig.withConnectTimeouts("tcp://b:61616?soKeepAlive=true", 900))
                .isEqualTo("tcp://b:61616?soKeepAlive=true&connectionTimeout=900&negotiateTimeout=900");
        assertThat(WorkloadMessagingConfig.withConnectTimeouts(
                "tcp://b:61616?connectionTimeout=1&negotiateTimeout=2", 900))
                .isEqualTo("tcp://b:61616?connectionTimeout=1&negotiateTimeout=2");
    }

    @Test
    @DisplayName("withConnectTimeouts no toca un failover:(...) ni otra URL que no sea tcp://")
    void withConnectTimeouts_dejaIntactasLasDemasUrls() {
        String failover = "failover:(tcp://b1:61616,tcp://b2:61616)?timeout=3000";

        assertThat(WorkloadMessagingConfig.withConnectTimeouts(failover, 900)).isEqualTo(failover);
        assertThat(WorkloadMessagingConfig.withConnectTimeouts("vm://localhost", 900)).isEqualTo("vm://localhost");
        assertThat(WorkloadMessagingConfig.withConnectTimeouts(null, 900)).isNull();
    }

    @Test
    @DisplayName("el convertidor genera JSON de texto y marca el tipo con un identificador logico")
    void convertidor_esJsonConTipoLogico() {
        MappingJackson2MessageConverter converter = config.workloadMessageConverter(MAPPER);

        assertThat(converter).extracting("typeIdPropertyName").isEqualTo("_type");
        assertThat(converter).extracting("targetType").hasToString("TEXT");
        assertThat(converter).extracting("idClassMappings").asInstanceOf(
                        org.assertj.core.api.InstanceOfAssertFactories.MAP)
                .containsEntry("workloadUpdate", WorkloadMessage.class);
    }

    @Test
    @DisplayName("el JmsTemplate publica mensajes persistentes con la calidad de servicio explicita")
    void plantilla_esPersistente() {
        JmsTemplate template = config.workloadJmsTemplate(new CachingConnectionFactory(
                new ActiveMQConnectionFactory("tcp://broker:61616")), config.workloadMessageConverter(MAPPER));

        assertThat(template.isExplicitQosEnabled()).isTrue();
        assertThat(template.getDeliveryMode()).isEqualTo(DeliveryMode.PERSISTENT);
        assertThat(template.isSessionTransacted()).as("el envio es inmediato, no atado a una sesion JMS").isFalse();
    }

    @Test
    @DisplayName("el cliente publicado es el de JMS y usa la cola configurada")
    void cliente_esElDeJms() {
        TrainerWorkloadClient client = config.trainerWorkloadClient(new JmsTemplate(), PROPERTIES);

        assertThat(client).isInstanceOf(JmsTrainerWorkloadClient.class);
        assertThat(client).extracting("queue").isEqualTo("trainer-workload.updates");
    }
}
