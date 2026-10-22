package com.gymcrm.discovery;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.netflix.eureka.server.EnableEurekaServer;

/**
 * Servidor de descubrimiento (Eureka) de la plataforma Gym.
 *
 * <p>Es la "agenda de telefonos" de los servicios: cuando {@code gym-crm} y
 * {@code trainer-workload-service} arrancan se anotan aca con su nombre y su direccion, y cuando uno
 * necesita llamar al otro le pregunta a Eureka quien es y donde esta, en vez de tener host y puerto
 * escritos a mano. Solo informa quien esta vivo; elegir a cual de las instancias llamar lo hace el
 * load balancer del lado del cliente.</p>
 *
 * <p>Desde Task_Messaging, gym-crm y trainer-workload-service ya no se llaman por HTTP (se comunican por una cola de
 * ActiveMQ), asi que el registro es informativo: sigue mostrando quien esta vivo, pero ninguna llamada depende de el.</p>
 *
 * <p>No tiene logica propia: {@link EnableEurekaServer} activa el registro y su API REST
 * ({@code /eureka/apps}) y el dashboard. La configuracion esta en {@code application.properties}.</p>
 */
@SpringBootApplication
@EnableEurekaServer
public class DiscoveryServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(DiscoveryServerApplication.class, args);
    }
}
