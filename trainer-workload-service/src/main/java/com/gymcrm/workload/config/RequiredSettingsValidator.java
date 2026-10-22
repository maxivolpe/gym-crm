package com.gymcrm.workload.config;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Corta el arranque con un mensaje claro si la configuracion del broker usa variables de entorno que no estan
 * definidas: todos los perfiles leen {@code BROKER_PASSWORD}, y stg/prod tambien {@code BROKER_URL}.
 *
 * <p>Sin esto el servicio no arrancaria bien, pero por un camino confuso y peor: el Binder de Spring Boot deja los
 * placeholders sin resolver como texto literal, asi que intentaria autenticarse con el password
 * {@code ${BROKER_PASSWORD}} o conectarse al host {@code ${BROKER_URL}}. {@link Environment#getProperty} en cambio es
 * estricto con los placeholders, y es lo que se usa aca. El mensaje nombra las variables, nunca valores.</p>
 *
 * <p>Es un {@link BeanFactoryPostProcessor} para correr antes de que se cree cualquier bean (incluido el consumidor);
 * Spring lo instancia antes de habilitar la inyeccion por constructor, por eso recibe el {@link Environment} via
 * {@link EnvironmentAware}. Solo exige el broker con {@code gymcrm.workload.messaging.enabled} (el valor normal).</p>
 */
@Component
public class RequiredSettingsValidator implements BeanFactoryPostProcessor, EnvironmentAware {

    static final List<String> MESSAGING_PROPERTIES = List.of(
            "spring.activemq.broker-url", "spring.activemq.user", "spring.activemq.password");

    private Environment environment;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
        if (!environment.getProperty("gymcrm.workload.messaging.enabled", Boolean.class, true)) {
            return;
        }
        List<String> problems = MESSAGING_PROPERTIES.stream()
                .map(this::problemWith)
                .filter(problem -> problem != null)
                .collect(Collectors.toList());
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Configuracion incompleta para el perfil "
                    + Arrays.toString(environment.getActiveProfiles()) + ". Definir las variables de entorno que "
                    + "faltan (ver README, 'Perfiles y entornos'): " + String.join("; ", problems));
        }
    }

    private String problemWith(String property) {
        try {
            environment.getProperty(property);
            return null;
        } catch (IllegalArgumentException unresolvedPlaceholder) {
            return property + ": " + unresolvedPlaceholder.getMessage();
        }
    }
}
