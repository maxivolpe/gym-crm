package com.gymcrm.broker;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Broker de mensajeria (ActiveMQ Classic) de la plataforma Gym.
 *
 * <p>Es el "buzon" entre los servicios: {@code gym-crm} deja ahi un aviso cada vez que se agenda o se cancela un
 * training, y {@code trainer-workload-service} lo retira cuando puede. Ninguno de los dos necesita que el otro
 * este vivo en ese momento: el broker guarda el aviso en disco hasta que alguien lo consume.</p>
 *
 * <p>Se corre como un proceso aparte, igual que el discovery-server:
 * {@code BROKER_PASSWORD=... java -jar message-broker.jar}. La configuracion esta en
 * {@code application.properties}.</p>
 */
@SpringBootApplication
public class MessageBrokerApplication {

    public static void main(String[] args) {
        SpringApplication.run(MessageBrokerApplication.class, args);
    }
}
