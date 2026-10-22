import jakarta.jms.Connection;
import jakarta.jms.DeliveryMode;
import jakarta.jms.Message;
import jakarta.jms.MessageConsumer;
import jakarta.jms.Session;
import jakarta.jms.TextMessage;
import org.apache.activemq.ActiveMQConnectionFactory;
import org.apache.activemq.command.ActiveMQQueue;

/**
 * Herramienta de prueba de scripts/verify-platform.sh: publica o retira mensajes de una cola a mano, con las mismas
 * credenciales que usan los servicios. Se ejecuta como codigo fuente (java -cp <jars de ActiveMQ> QueueProbe.java ...);
 * no forma parte de ningun servicio.
 *
 *   send  <url> <usuario> <password> <cola> <tipo|-> <cuerpo>   publica un mensaje de texto (tipo "-" = sin propiedad _type)
 *   drain <url> <usuario> <password> <cola>                     retira y muestra todos los mensajes de la cola
 */
public class QueueProbe {

    public static void main(String[] args) throws Exception {
        ActiveMQConnectionFactory factory = new ActiveMQConnectionFactory(args[1]);
        factory.setUserName(args[2]);
        factory.setPassword(args[3]);
        try (Connection connection = factory.createConnection()) {
            connection.start();
            Session session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
            ActiveMQQueue queue = new ActiveMQQueue(args[4]);
            switch (args[0]) {
                case "send" -> {
                    TextMessage message = session.createTextMessage(args[6]);
                    if (!"-".equals(args[5])) {
                        message.setStringProperty("_type", args[5]);
                    }
                    session.createProducer(queue).send(message);
                    System.out.println("SENT");
                }
                case "drain" -> {
                    MessageConsumer consumer = session.createConsumer(queue);
                    int count = 0;
                    Message message;
                    while ((message = consumer.receive(1500)) != null) {
                        count++;
                        System.out.println("MSG#" + count
                                + " persistent=" + (message.getJMSDeliveryMode() == DeliveryMode.PERSISTENT)
                                + " reason=" + message.getStringProperty("dlqReason")
                                + " cause=" + message.getStringProperty("dlqDeliveryFailureCause")
                                + " body=" + ((TextMessage) message).getText());
                    }
                    System.out.println("DRAINED " + count);
                }
                default -> throw new IllegalArgumentException("modo desconocido: " + args[0]);
            }
        }
    }
}
