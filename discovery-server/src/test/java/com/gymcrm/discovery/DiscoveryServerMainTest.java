package com.gymcrm.discovery;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.boot.SpringApplication;

import static org.mockito.Mockito.mockStatic;

/**
 * {@code main} solo delega en {@link SpringApplication#run}. Se prueba con un mock estatico en vez
 * de levantar un segundo servidor Eureka en la misma JVM: es instantaneo y no deja contextos abiertos.
 * El arranque real lo cubre {@link DiscoveryServerApplicationTest}.
 */
class DiscoveryServerMainTest {

    @Test
    @DisplayName("main arranca la aplicacion con su propia clase y los argumentos recibidos")
    void main_delegaEnSpringApplicationRun() {
        String[] args = {"--server.port=0"};

        try (MockedStatic<SpringApplication> spring = mockStatic(SpringApplication.class)) {
            DiscoveryServerApplication.main(args);

            spring.verify(() -> SpringApplication.run(DiscoveryServerApplication.class, args));
        }
    }

    @Test
    @DisplayName("la clase de arranque se puede instanciar (la usa Spring como configuracion)")
    void constructor_esInstanciable() {
        new DiscoveryServerApplication();
    }
}
