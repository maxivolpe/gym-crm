package com.gymcrm.actuator.health;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.Status;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * El reloj es un {@link LongSupplier} controlado por el test: la latencia "medida" es exactamente la
 * que se simula, asi UP / DEGRADED no dependen de la velocidad de la maquina (FIRST: repetible).
 */
@ExtendWith(MockitoExtension.class)
class DatabaseLatencyHealthIndicatorTest {

    private static final DatabaseHealthProperties PROPERTIES =
            new DatabaseHealthProperties(Duration.ofMillis(200), Duration.ofSeconds(3));

    @Mock
    private DataSource dataSource;

    @Mock
    private Connection connection;

    /** Primera lectura del reloj = inicio, segunda = fin: la diferencia es la latencia simulada. */
    private DatabaseLatencyHealthIndicator indicatorTaking(long latencyMs) {
        Iterator<Long> readings = List.of(0L, TimeUnit.MILLISECONDS.toNanos(latencyMs)).iterator();
        return new DatabaseLatencyHealthIndicator(dataSource, PROPERTIES, readings::next);
    }

    @Test
    void health_conLatenciaDentroDelUmbral_esUpYMuestraLatenciaYUmbral() throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(anyInt())).thenReturn(true);

        Health health = indicatorTaking(50).health();

        assertEquals(Status.UP, health.getStatus());
        assertEquals(50L, health.getDetails().get("latencyMs"));
        assertEquals(200L, health.getDetails().get("thresholdMs"));
    }

    @Test
    void health_conLatenciaPorEncimaDelUmbral_esDegraded() throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(anyInt())).thenReturn(true);

        Health health = indicatorTaking(450).health();

        assertEquals(DatabaseLatencyHealthIndicator.DEGRADED, health.getStatus());
        assertEquals(450L, health.getDetails().get("latencyMs"));
    }

    @Test
    void health_siLaConexionNoValida_esDown() throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(anyInt())).thenReturn(false);

        Health health = indicatorTaking(10).health();

        assertEquals(Status.DOWN, health.getStatus());
    }

    @Test
    void health_siNoSePuedeObtenerConexion_esDownConElError() throws SQLException {
        when(dataSource.getConnection()).thenThrow(new SQLException("Connection refused"));

        Health health = indicatorTaking(10).health();

        assertEquals(Status.DOWN, health.getStatus());
        assertTrue(health.getDetails().get("error").toString().contains("SQLException"));
    }

    @Test
    void health_validaConElTimeoutConfiguradoYCierraLaConexion() throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(anyInt())).thenReturn(true);

        indicatorTaking(10).health();

        verify(connection).isValid(3);
        verify(connection).close();
    }

    @Test
    void health_conTimeoutMenorAUnSegundo_usaElMinimoDeUnSegundo() throws SQLException {
        // isValid(0) significaria "esperar para siempre": nunca debe llegar un 0.
        DatabaseHealthProperties subSecond = new DatabaseHealthProperties(Duration.ofMillis(200), Duration.ofMillis(300));
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(anyInt())).thenReturn(true);

        new DatabaseLatencyHealthIndicator(dataSource, subSecond, () -> 0L).health();

        verify(connection).isValid(1);
    }
}
