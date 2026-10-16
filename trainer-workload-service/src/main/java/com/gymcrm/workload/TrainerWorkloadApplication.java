package com.gymcrm.workload;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Punto de arranque del microservicio de workload de los trainers.
 *
 * <p>{@link ConfigurationPropertiesScan} registra los records {@code @ConfigurationProperties} del
 * paquete, p. ej. la configuracion de los tokens de servicio
 * ({@link com.gymcrm.workload.security.ServiceJwtProperties}).</p>
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class TrainerWorkloadApplication {

    public static void main(String[] args) {
        SpringApplication.run(TrainerWorkloadApplication.class, args);
    }
}
