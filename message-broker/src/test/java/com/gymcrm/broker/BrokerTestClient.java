package com.gymcrm.broker;

import jakarta.jms.Connection;
import jakarta.jms.JMSException;
import jakarta.jms.Message;
import jakarta.jms.MessageConsumer;
import jakarta.jms.MessageProducer;
import jakarta.jms.Session;
import jakarta.jms.TextMessage;
import org.apache.activemq.ActiveMQConnectionFactory;
import org.apache.activemq.broker.BrokerService;
import org.apache.activemq.command.ActiveMQQueue;

/**
 * Cliente JMS minimo, solo para los tests del broker: abre una conexion por operacion y habla JMS "a mano".
 * (Los servicios reales NO hacen esto: usan JmsTemplate y @JmsListener de Spring.)
 */
final class BrokerTestClient {

    private BrokerTestClient() {
    }

    /** Direccion real del broker, util cuando se levanto con puerto 0. */
    static String urlOf(BrokerService broker) throws Exception {
        return broker.getTransportConnectors().get(0).getConnectUri().toString();
    }

    static ActiveMQConnectionFactory factory(String url, String username, String password) {
        ActiveMQConnectionFactory factory = new ActiveMQConnectionFactory(url);
        factory.setUserName(username);
        factory.setPassword(password);
        // Sin esperas entre reintentos: los tests no tienen por que dormir.
        factory.getRedeliveryPolicy().setInitialRedeliveryDelay(0);
        factory.getRedeliveryPolicy().setRedeliveryDelay(0);
        return factory;
    }

    static void send(ActiveMQConnectionFactory factory, String queue, String text) throws JMSException {
        try (Connection connection = factory.createConnection()) {
            connection.start();
            Session session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
            MessageProducer producer = session.createProducer(new ActiveMQQueue(queue));
            producer.send(session.createTextMessage(text));
        }
    }

    /** Retira un mensaje de texto, o devuelve null si no llega ninguno dentro del plazo. */
    static String receive(ActiveMQConnectionFactory factory, String queue, long timeoutMillis) throws JMSException {
        try (Connection connection = factory.createConnection()) {
            connection.start();
            Session session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
            MessageConsumer consumer = session.createConsumer(new ActiveMQQueue(queue));
            Message message = consumer.receive(timeoutMillis);
            return message == null ? null : ((TextMessage) message).getText();
        }
    }

    /**
     * Recibe el mensaje en una sesion transaccional y la deshace ({@code rollback}) cada vez, como lo hace un
     * consumidor cuyo procesamiento falla. Despues de agotar los reintentos del cliente el broker lo manda a la DLQ.
     */
    static void failToProcess(ActiveMQConnectionFactory factory, String queue, int maxRedeliveries)
            throws JMSException {
        factory.getRedeliveryPolicy().setMaximumRedeliveries(maxRedeliveries);
        try (Connection connection = factory.createConnection()) {
            connection.start();
            Session session = connection.createSession(true, Session.SESSION_TRANSACTED);
            MessageConsumer consumer = session.createConsumer(new ActiveMQQueue(queue));
            // 1 entrega inicial + maxRedeliveries reintentos; el ultimo rollback dispara el traslado a la DLQ.
            for (int attempt = 0; attempt <= maxRedeliveries; attempt++) {
                Message message = consumer.receive(2000);
                if (message == null) {
                    break;
                }
                session.rollback();
            }
            // Un receive mas: da tiempo a que el broker procese el "poison ack" antes de cerrar la conexion.
            consumer.receive(500);
        }
    }
}
