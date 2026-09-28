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
 * Corta el arranque con un mensaje claro si la configuracion de la base usa variables de entorno
 * que no estan definidas (dev/stg/prod leen DB_PASSWORD, y stg/prod tambien DB_HOST y DB_USERNAME).
 *
 * <p>Sin esto la app tampoco arrancaria, pero por un camino confuso y peor: el Binder de Spring Boot
 * deja los placeholders sin resolver como texto literal, asi que intentaria conectarse al host
 * {@code ${DB_HOST}} ({@code UnknownHostException}) o le mandaria a PostgreSQL el password
 * {@code ${DB_PASSWORD}} ({@code password authentication failed}). {@link Environment#getProperty}
 * en cambio es estricto con los placeholders, y es lo que se usa aca.</p>
 *
 * <p>Es un {@link BeanFactoryPostProcessor} para correr antes de que se cree cualquier bean, incluido
 * el DataSource: con datos incompletos nunca se llega a abrir una conexion. Spring lo instancia
 * antes de habilitar la inyeccion por constructor, por eso recibe el {@link Environment} via
 * {@link EnvironmentAware}. El mensaje nombra las variables que faltan, nunca valores.</p>
 */
@Component
public class DataSourceSettingsValidator implements BeanFactoryPostProcessor, EnvironmentAware {

    static final List<String> DATASOURCE_PROPERTIES = List.of(
            "spring.datasource.url", "spring.datasource.username", "spring.datasource.password");

    private Environment environment;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
        List<String> problems = new ArrayList<>();
        for (String property : DATASOURCE_PROPERTIES) {
            try {
                environment.getProperty(property);
            } catch (IllegalArgumentException unresolvedPlaceholder) {
                problems.add(property + ": " + unresolvedPlaceholder.getMessage());
            }
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Configuracion de base de datos incompleta para el perfil "
                    + Arrays.toString(environment.getActiveProfiles()) + ". Definir las variables de entorno "
                    + "que faltan (ver README, 'Perfiles y entornos'): " + String.join("; ", problems));
        }
    }
}
