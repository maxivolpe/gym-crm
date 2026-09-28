package com.gymcrm.actuator.health;

import com.gymcrm.dao.TrainingTypeDao;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.actuate.health.AbstractHealthIndicator;
import org.springframework.boot.actuate.health.Health;
import org.springframework.stereotype.Component;

/**
 * Health indicator propio (punto 2.a), componente {@code trainingTypeCatalog} de /actuator/health.
 *
 * <p>Chequeo de negocio, no de infraestructura: la base puede estar arriba y aun asi la app no
 * servir si el catalogo constante {@code training_types} (Nota 12) no se sembro, porque sin tipos
 * no se puede registrar un trainer (su especializacion) ni agendar un training. Pasa por ejemplo
 * si en stg/prod falla {@code db/postgresql/data.sql}. Catalogo vacio = DOWN; si la consulta
 * falla, {@link AbstractHealthIndicator} tambien reporta DOWN y loguea la excepcion.</p>
 */
@Component
public class TrainingTypeCatalogHealthIndicator extends AbstractHealthIndicator {

    private static final Logger log = LoggerFactory.getLogger(TrainingTypeCatalogHealthIndicator.class);

    private final TrainingTypeDao trainingTypeDao;

    public TrainingTypeCatalogHealthIndicator(TrainingTypeDao trainingTypeDao) {
        super("Fallo el chequeo del catalogo de tipos de entrenamiento");
        this.trainingTypeDao = trainingTypeDao;
    }

    @Override
    protected void doHealthCheck(Health.Builder builder) {
        long trainingTypes = trainingTypeDao.count();
        builder.withDetail("trainingTypes", trainingTypes);

        if (trainingTypes == 0) {
            log.warn("El catalogo training_types esta vacio: no se pueden registrar trainers ni trainings");
            builder.down().withDetail("reason", "El catalogo training_types esta vacio");
            return;
        }
        log.debug("Catalogo training_types cargado con {} tipos", trainingTypes);
        builder.up();
    }
}
