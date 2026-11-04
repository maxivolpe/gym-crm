package com.gymcrm.integration.steps;

import com.gymcrm.integration.platform.Platform;
import com.gymcrm.integration.support.IntegrationWorld;
import com.gymcrm.testsupport.queue.DeadLetterContext;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import jakarta.jms.Connection;
import jakarta.jms.JMSException;
import jakarta.jms.JMSSecurityException;
import org.apache.activemq.ActiveMQConnectionFactory;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * El broker REAL visto como lo veria quien opera la plataforma: se le pone un mensaje que no es un aviso (como si lo
 * hubiera publicado un productor equivocado) y se intenta conectar con credenciales que no son las de gym-crm. Lo que
 * quedo en la cola de mensajes muertos se mira con los pasos comunes ({@code DeadLetterSteps}, de test-support), y que el
 * servicio de horas siga funcionando despues se comprueba con sus pasos de siempre.
 */
public class BrokerSteps {

    private static final String TYPE = "_type";
    private static final String GROUP_ID = "JMSXGroupID";
    private static final String NO_TYPE = "none";

    private final IntegrationWorld world;
    private JMSException refusal;

    public BrokerSteps(IntegrationWorld world) {
        this.world = world;
    }

    // ---- mensajes que no son avisos ----

    /** Un mensaje con el tipo que se diga (o {@code none} para ninguno) y el texto que se diga, sea o no JSON. */
    @When("a message of type {string} with the text {string} is placed straight on the workload queue")
    public void placesMessage(String type, String text) {
        Map<String, String> properties = new LinkedHashMap<>();
        if (!NO_TYPE.equals(type)) {
            properties.put(TYPE, type);
        }
        properties.put(GROUP_ID, world.scenarioId());
        properties.put(DeadLetterContext.OWNER_PROPERTY, world.scenarioId());
        world.platform().queue().publish(Platform.WORKLOAD_QUEUE, text, properties);
    }

    // ---- credenciales del broker ----

    /**
     * Un cliente que no es gym-crm intenta conectarse al broker. Se abre la conexion DIRECTO, sin la sonda de la plataforma:
     * la sonda reintenta ante una falla y ese reintento taparia la causa real del rechazo.
     */
    @When("a client connecting as {string} with the password {string} tries to open a connection to the broker")
    public void triesToConnect(String user, String password) throws JMSException {
        try (Connection connection = new ActiveMQConnectionFactory(user, password, world.platform().brokerUrl())
                .createConnection()) {
            connection.start();
        } catch (JMSException rejected) {
            this.refusal = rejected;
        }
    }

    @Then("the broker refuses the connection with a security error")
    public void brokerRefuses() {
        assertThat(refusal).as("el broker tendria que haber rechazado las credenciales").isNotNull()
                .isInstanceOf(JMSSecurityException.class);
    }
}
