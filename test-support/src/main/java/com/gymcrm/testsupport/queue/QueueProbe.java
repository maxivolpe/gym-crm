package com.gymcrm.testsupport.queue;

import jakarta.jms.JMSException;
import jakarta.jms.Message;
import jakarta.jms.QueueBrowser;
import jakarta.jms.Session;
import jakarta.jms.TextMessage;
import org.apache.activemq.ActiveMQConnectionFactory;
import org.springframework.jms.JmsException;
import org.springframework.jms.connection.CachingConnectionFactory;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.jms.support.converter.MessageConverter;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Los ojos y las manos de un test sobre el broker: lee lo que hay en una cola (por ejemplo lo que gym-crm publico, o lo
 * que quedo en la DLQ) y publica mensajes como lo haria gym-crm (o mensajes rotos a proposito). Usa {@link JmsTemplate},
 * igual que los servicios. Es un cliente MAS del broker: lo que lee de una cola lo saca de ella.
 */
public final class QueueProbe implements AutoCloseable {

    private static final Duration DRAIN_WAIT = Duration.ofMillis(300);

    private final CachingConnectionFactory connectionFactory;
    private final JmsTemplate template;

    public QueueProbe(String brokerUrl, String username, String password) {
        this.connectionFactory = new CachingConnectionFactory(
                new ActiveMQConnectionFactory(username, password, brokerUrl));
        this.template = new JmsTemplate(connectionFactory);
        this.template.setMessageConverter(new TextMessageConverter());
    }

    /** Retira el proximo mensaje de la cola; espera hasta {@code timeout} a que llegue uno. */
    public Optional<QueueMessage> next(String queue, Duration timeout) {
        JmsTemplate reader = new JmsTemplate(connectionFactory);
        reader.setMessageConverter(new TextMessageConverter());
        reader.setReceiveTimeout(timeout.toMillis());
        return Optional.ofNullable((QueueMessage) reader.receiveAndConvert(queue));
    }

    /** Retira todo lo que haya en la cola en este momento, en orden. */
    public List<QueueMessage> drain(String queue) {
        List<QueueMessage> messages = new ArrayList<>();
        Optional<QueueMessage> message;
        while ((message = next(queue, DRAIN_WAIT)).isPresent()) {
            messages.add(message.get());
        }
        return messages;
    }

    /** Cuantos mensajes hay en la cola, sin retirarlos. */
    public int depth(String queue) {
        Integer count = template.browse(queue,
                (Session session, QueueBrowser browser) -> Collections.list(browser.getEnumeration()).size());
        return count == null ? 0 : count;
    }

    /**
     * Publica un mensaje de texto con esas propiedades de cabecera. Si el broker se reinicio desde la ultima vez, la conexion
     * que guardaba la sonda esta muerta: se descarta y se reintenta UNA vez con una nueva (la sonda es un cliente mas del
     * broker, y un cliente bien hecho se recupera de un reinicio).
     */
    public void publish(String queue, String body, Map<String, String> properties) {
        QueueMessage message = new QueueMessage(body, properties);
        try {
            template.convertAndSend(queue, message);
        } catch (JmsException brokerWasRestarted) {
            connectionFactory.resetConnection();
            template.convertAndSend(queue, message);
        }
    }

    @Override
    public void close() {
        connectionFactory.destroy();
    }

    /** Traduce entre {@link QueueMessage} y un TextMessage de JMS, en los dos sentidos. */
    private static final class TextMessageConverter implements MessageConverter {

        @Override
        public Message toMessage(Object object, Session session) throws JMSException {
            QueueMessage source = (QueueMessage) object;
            TextMessage message = session.createTextMessage(source.body());
            for (Map.Entry<String, String> property : source.properties().entrySet()) {
                message.setStringProperty(property.getKey(), property.getValue());
            }
            return message;
        }

        @Override
        public Object fromMessage(Message message) throws JMSException {
            Map<String, String> properties = new LinkedHashMap<>();
            properties.put(QueueMessage.MESSAGE_ID, message.getJMSMessageID());
            Enumeration<?> names = message.getPropertyNames();
            while (names.hasMoreElements()) {
                String name = (String) names.nextElement();
                properties.put(name, message.getStringProperty(name));
            }
            String body = message instanceof TextMessage text ? text.getText() : "";
            return new QueueMessage(body, properties);
        }
    }
}
