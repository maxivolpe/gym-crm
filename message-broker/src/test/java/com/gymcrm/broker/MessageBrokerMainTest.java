package com.gymcrm.broker;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.boot.SpringApplication;

import static org.mockito.Mockito.mockStatic;

/**
 * {@code main} solo delega en {@link SpringApplication#run}: se prueba con un mock estatico para no levantar un
 * segundo broker en la misma JVM. El arranque real lo cubre {@link BrokerIntegrationTest}.
 */
class MessageBrokerMainTest {

    @Test
    @DisplayName("main arranca la aplicacion con su propia clase y los argumentos recibidos")
    void main_delegaEnSpringApplicationRun() {
        String[] args = {"--gymcrm.broker.port=0"};

        try (MockedStatic<SpringApplication> spring = mockStatic(SpringApplication.class)) {
            MessageBrokerApplication.main(args);

            spring.verify(() -> SpringApplication.run(MessageBrokerApplication.class, args));
        }
    }

    @Test
    @DisplayName("la clase de arranque se puede instanciar (la usa Spring como configuracion)")
    void constructor_esInstanciable() {
        new MessageBrokerApplication();
    }
}
