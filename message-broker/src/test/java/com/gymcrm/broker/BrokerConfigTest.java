package com.gymcrm.broker;

import org.apache.activemq.broker.BrokerPlugin;
import org.apache.activemq.broker.region.policy.IndividualDeadLetterStrategy;
import org.apache.activemq.broker.region.policy.PolicyEntry;
import org.apache.activemq.broker.region.policy.PolicyMap;
import org.apache.activemq.command.ActiveMQDestination;
import org.apache.activemq.command.ActiveMQQueue;
import org.apache.activemq.security.SimpleAuthenticationPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

/** Las piezas del broker, una por una y sin arrancarlo (el arranque real lo prueba BrokerIntegrationTest). */
class BrokerConfigTest {

    private static final BrokerProperties PROPERTIES = new BrokerProperties("gym-broker", "localhost", 0, false,
            "activemq-data", List.of("trainer-workload.updates"), "gymcrm", "unit-test-password", false);

    @Test
    @DisplayName("la autenticacion tiene un unico usuario y no permite acceso anonimo")
    void authentication_unUsuarioYSinAnonimos() {
        BrokerPlugin plugin = BrokerConfig.authentication(PROPERTIES);

        assertThat(plugin).isInstanceOf(SimpleAuthenticationPlugin.class);
        SimpleAuthenticationPlugin authentication = (SimpleAuthenticationPlugin) plugin;
        assertThat(authentication.isAnonymousAccessAllowed()).isFalse();
        assertThat(authentication.getUserPasswords()).containsExactly(entry("gymcrm", "unit-test-password"));
        assertThat(authentication.getUserGroups()).containsOnlyKeys("gymcrm");
    }

    @Test
    @DisplayName("cada cola tiene su propia cola de mensajes muertos con el prefijo DLQ.")
    void deadLetterPolicy_esIndividualPorCola() {
        PolicyMap policy = BrokerConfig.deadLetterPolicy();

        PolicyEntry entry = policy.getEntryFor(new ActiveMQQueue("cualquier.cola"));
        assertThat(entry.getDeadLetterStrategy()).isInstanceOfSatisfying(IndividualDeadLetterStrategy.class,
                strategy -> {
                    assertThat(strategy.getQueuePrefix()).isEqualTo("DLQ.");
                    assertThat(strategy.isUseQueueForQueueMessages()).isTrue();
                    assertThat(strategy.isProcessExpired()).isFalse();
                    assertThat(strategy.isProcessNonPersistent()).isFalse();
                });
    }

    @Test
    @DisplayName("se crean las colas configuradas y la DLQ de cada una")
    void queuesToCreate_incluyeLaDlqDeCadaCola() {
        ActiveMQDestination[] destinations = BrokerConfig.queuesToCreate(List.of("a.b", "c"));

        assertThat(destinations).extracting(ActiveMQDestination::getPhysicalName)
                .containsExactly("a.b", "DLQ.a.b", "c", "DLQ.c");
        assertThat(destinations).allMatch(ActiveMQDestination::isQueue);
    }
}
