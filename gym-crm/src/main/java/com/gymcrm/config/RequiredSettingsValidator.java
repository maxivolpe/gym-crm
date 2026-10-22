package com.gymcrm.config;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Corta el arranque con un mensaje claro si la configuracion usa variables de entorno que no estan
 * definidas: dev/stg/prod leen {@code DB_PASSWORD} y {@code JWT_SECRET}, y stg/prod tambien
 * {@code DB_HOST} y {@code DB_USERNAME}. Con la mensajeria habilitada, todos los perfiles exigen
 * {@code BROKER_PASSWORD}, y stg/prod tambien {@code BROKER_URL}.
 *
 * <p>Sin esto la app tampoco arrancaria bien, pero por un camino confuso y peor: el Binder de Spring
 * Boot deja los placeholders sin resolver como texto literal, asi que intentaria conectarse al host
 * {@code ${DB_HOST}} ({@code UnknownHostException}), le mandaria a PostgreSQL el password
 * {@code ${DB_PASSWORD}}, o firmaria los JWT con la clave literal {@code ${JWT_SECRET}} (un secreto
 * publico). {@link Environment#getProperty} en cambio es estricto con los placeholders, y es lo que se
 * usa aca.</p>
 *
 * <p>Es un {@link BeanFactoryPostProcessor} para correr antes de que se cree cualquier bean, incluido
 * el DataSource: con datos incompletos nunca se llega a abrir una conexion. Spring lo instancia
 * antes de habilitar la inyeccion por constructor, por eso recibe el {@link Environment} via
 * {@link EnvironmentAware}. El mensaje nombra las variables que faltan, nunca valores.</p>
 */
@Component
public class RequiredSettingsValidator implements BeanFactoryPostProcessor, EnvironmentAware {

    static final List<String> REQUIRED_PROPERTIES = List.of(
            "spring.datasource.url", "spring.datasource.username", "spring.datasource.password",
            "gymcrm.security.jwt.secret");

    /**
     * Conexion con el broker de mensajeria ({@code BROKER_URL}, {@code BROKER_USERNAME}, {@code BROKER_PASSWORD}).
     * Solo se exige con la integracion habilitada: con {@code gymcrm.integration.workload.enabled=false} gym-crm corre
     * solo, sin broker, y no tiene por que pedir sus credenciales.
     */
    static final List<String> MESSAGING_PROPERTIES = List.of(
            "spring.activemq.broker-url", "spring.activemq.user", "spring.activemq.password");

    private Environment environment;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
        List<String> problems = new ArrayList<>();
        List<String> required = new ArrayList<>(REQUIRED_PROPERTIES);
        if (environment.getProperty("gymcrm.integration.workload.enabled", Boolean.class, true)) {
            required.addAll(MESSAGING_PROPERTIES);
        }
        for (String property : required) {
            try {
                environment.getProperty(property);
            } catch (IllegalArgumentException unresolvedPlaceholder) {
                problems.add(property + ": " + unresolvedPlaceholder.getMessage());
            }
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Configuracion incompleta para el perfil "
                    + Arrays.toString(environment.getActiveProfiles()) + ". Definir las variables de entorno "
                    + "que faltan (ver README, 'Perfiles y entornos'): " + String.join("; ", problems));
        }
    }
}
