package com.gymcrm;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Punto de arranque de la aplicacion, ahora sobre Spring Boot.
 *
 * <p>Antes esta clase levantaba el contenedor a mano con
 * {@code new AnnotationConfigApplicationContext(AppConfig.class)} y pedia el bean GymFacade con
 * getBean(). Con Spring Boot eso lo hace {@link SpringApplication#run}: crea el contexto,
 * ejecuta el component scan del paquete {@code com.gymcrm} (implicito en
 * {@link SpringBootApplication}), aplica la autoconfiguracion —incluida la de Spring AOP, que
 * llega por spring-boot-starter-aop— y deja la aplicacion corriendo.</p>
 *
 * <p>La logica de demostracion que antes vivia en este {@code main} se movio a
 * {@link com.gymcrm.console.ConsoleRunner}, un bean {@code CommandLineRunner} que Spring ejecuta
 * solo, una vez que el contexto quedo armado. Desde el modulo REST esa demo esta apagada por
 * defecto y solo corre con {@code --gymcrm.console-demo=true}.</p>
 *
 * <p>{@link ConfigurationPropertiesScan} registra los records {@code @ConfigurationProperties} del
 * paquete: los umbrales del health ({@link com.gymcrm.actuator.health.DatabaseHealthProperties}) y la
 * configuracion de seguridad ({@link com.gymcrm.security.jwt.JwtProperties},
 * {@link com.gymcrm.security.bruteforce.LoginAttemptProperties}, {@link com.gymcrm.security.CorsProperties}).</p>
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class GymCrmApplication {

    public static void main(String[] args) {
        SpringApplication.run(GymCrmApplication.class, args);
    }
}
