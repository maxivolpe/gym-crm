package com.gymcrm.workload.config;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Corta el arranque con un mensaje claro si la configuracion usa variables de entorno que no estan definidas:
 * {@code MONGODB_URI} (la base, siempre) y, con el consumo de la cola encendido, {@code BROKER_PASSWORD} en todos los
 * perfiles y {@code BROKER_URL} en stg/prod.
 *
 * <p>Sin esto el servicio no arrancaria bien, pero por un camino confuso y peor: el Binder de Spring Boot deja los
 * placeholders sin resolver como texto literal, asi que intentaria autenticarse con el password
 * {@code ${BROKER_PASSWORD}}, conectarse al host {@code ${BROKER_URL}} o a la base {@code ${MONGODB_URI}}.
 * {@link Environment#getProperty} en cambio es estricto con los placeholders, y es lo que se usa aca. El mensaje nombra
 * las variables, nunca valores (la URI de Mongo trae usuario y password).</p>
 *
 * <p>Es un {@link BeanFactoryPostProcessor} para correr antes de que se cree cualquier bean (incluido el consumidor);
 * Spring lo instancia antes de habilitar la inyeccion por constructor, por eso recibe el {@link Environment} via
 * {@link EnvironmentAware}. El broker solo se exige con {@code gymcrm.workload.messaging.enabled} (el valor normal).</p>
 */
@Component
public class RequiredSettingsValidator implements BeanFactoryPostProcessor, EnvironmentAware {

    static final List<String> MESSAGING_PROPERTIES = List.of(
            "spring.activemq.broker-url", "spring.activemq.user", "spring.activemq.password");

    static final List<String> DATABASE_PROPERTIES = List.of("spring.data.mongodb.uri");

    private Environment environment;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
        List<String> problems = new ArrayList<>(problemsIn(DATABASE_PROPERTIES));
        if (environment.getProperty("gymcrm.workload.messaging.enabled", Boolean.class, true)) {
            problems.addAll(problemsIn(MESSAGING_PROPERTIES));
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Configuracion incompleta para el perfil "
                    + Arrays.toString(environment.getActiveProfiles()) + ". Definir las variables de entorno que "
                    + "faltan (ver README, 'Perfiles y entornos'): " + String.join("; ", problems));
        }
    }

    private List<String> problemsIn(List<String> properties) {
        return properties.stream().map(this::problemWith).filter(problem -> problem != null).toList();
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
