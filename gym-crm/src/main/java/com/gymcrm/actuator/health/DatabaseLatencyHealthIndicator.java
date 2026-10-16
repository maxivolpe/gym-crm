package com.gymcrm.actuator.health;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.health.AbstractHealthIndicator;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.Status;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.Duration;
import java.util.function.LongSupplier;

/**
 * Health indicator propio (punto 2.a), componente {@code databaseLatency} de /actuator/health.
 *
 * <p>Boot ya trae el indicador {@code db}, que solo dice si la base responde. Este mide ademas
 * CUANTO tarda (pedir una conexion al pool + validarla) y lo compara con un umbral por entorno,
 * para detectar una base lenta antes de que se caiga:</p>
 * <ul>
 *     <li>UP: respondio dentro del umbral.</li>
 *     <li>DEGRADED: respondio, pero por encima del umbral. La app sigue atendiendo (HTTP 200).</li>
 *     <li>DOWN: la conexion no valido dentro del timeout, o fallo al pedirla (HTTP 503).
 *     {@link AbstractHealthIndicator} convierte cualquier excepcion en DOWN y la loguea.</li>
 * </ul>
 */
@Component
public class DatabaseLatencyHealthIndicator extends AbstractHealthIndicator {

    /** Estado propio; su prioridad en el agregado la fija management.endpoint.health.status.order. */
    public static final Status DEGRADED =
            new Status("DEGRADED", "La base responde por encima del umbral de latencia");

    private static final Logger log = LoggerFactory.getLogger(DatabaseLatencyHealthIndicator.class);

    private final DataSource dataSource;
    private final DatabaseHealthProperties properties;
    private final LongSupplier nanoClock;

    @Autowired
    public DatabaseLatencyHealthIndicator(DataSource dataSource, DatabaseHealthProperties properties) {
        this(dataSource, properties, System::nanoTime);
    }

    /** Permite a los tests fijar el reloj y probar UP/DEGRADED sin depender de la velocidad real. */
    DatabaseLatencyHealthIndicator(DataSource dataSource, DatabaseHealthProperties properties,
                                   LongSupplier nanoClock) {
        super("Fallo el chequeo de latencia de la base de datos");
        this.dataSource = dataSource;
        this.properties = properties;
        this.nanoClock = nanoClock;
    }

    @Override
    protected void doHealthCheck(Health.Builder builder) throws Exception {
        long start = nanoClock.getAsLong();
        boolean valid;
        try (Connection connection = dataSource.getConnection()) {
            valid = connection.isValid(timeoutSeconds());
        }
        long latencyMs = Duration.ofNanos(nanoClock.getAsLong() - start).toMillis();
        long thresholdMs = properties.maxLatency().toMillis();
        builder.withDetail("latencyMs", latencyMs).withDetail("thresholdMs", thresholdMs);

        if (!valid) {
            log.warn("La base no valido la conexion en {} ms (timeout {})", latencyMs, properties.timeout());
            builder.down();
        } else if (latencyMs > thresholdMs) {
            log.warn("Base de datos lenta: respondio en {} ms, umbral {} ms", latencyMs, thresholdMs);
            builder.status(DEGRADED);
        } else {
            log.debug("Base de datos respondio en {} ms (umbral {} ms)", latencyMs, thresholdMs);
            builder.up();
        }
    }

    /** {@link Connection#isValid} recibe segundos enteros y 0 significa "sin timeout": minimo 1. */
    private int timeoutSeconds() {
        return (int) Math.max(1, properties.timeout().toSeconds());
    }
}
