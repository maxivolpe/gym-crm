package com.gymcrm.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/**
 * Deja en el log, al terminar el arranque, contra que entorno y que base quedo corriendo la app
 * (Task_Spring_Boot, punto 3). Boot ya informa el perfil activo, pero no la base: esta linea
 * permite confirmar de un vistazo que, por ejemplo, prod no quedo apuntando a una base de dev.
 */
@Component
public class StartupEnvironmentLogger {

    private static final Logger log = LoggerFactory.getLogger(StartupEnvironmentLogger.class);

    private final Environment environment;

    public StartupEnvironmentLogger(Environment environment) {
        this.environment = environment;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void logEnvironment() {
        String[] profiles = environment.getActiveProfiles().length > 0
                ? environment.getActiveProfiles()
                : environment.getDefaultProfiles();
        log.info("Gym CRM listo | entorno={} | perfiles={} | base de datos={}",
                environment.getProperty("gymcrm.environment"),
                Arrays.toString(profiles),
                withoutParameters(environment.getProperty("spring.datasource.url")));
    }

    /**
     * La URL JDBC sin sus parametros: tanto {@code ?...} (PostgreSQL) como {@code ;...} (H2) pueden
     * llevar credenciales (password=...), y al log solo le interesa servidor y base.
     */
    static String withoutParameters(String jdbcUrl) {
        if (jdbcUrl == null) {
            return "(no configurada)";
        }
        int cut = jdbcUrl.length();
        for (char separator : new char[] {'?', ';'}) {
            int index = jdbcUrl.indexOf(separator);
            if (index >= 0) {
                cut = Math.min(cut, index);
            }
        }
        return jdbcUrl.substring(0, cut);
    }
}
