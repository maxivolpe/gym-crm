package com.gymcrm.actuator.metrics;

import com.gymcrm.dao.TraineeDao;
import com.gymcrm.dao.TrainerDao;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ActiveUsersMetricsTest {

    @Mock
    private TraineeDao traineeDao;

    @Mock
    private TrainerDao trainerDao;

    private SimpleMeterRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        new ActiveUsersMetrics(traineeDao, trainerDao).bindTo(registry);
    }

    private Gauge gauge(String role) {
        return registry.get(MetricNames.ACTIVE_USERS).tag(MetricNames.TAG_ROLE, role).gauge();
    }

    @Test
    void bindTo_registraUnGaugePorRolConSuDescripcion() {
        assertEquals(2, registry.get(MetricNames.ACTIVE_USERS).gauges().size());
        assertEquals(MetricNames.ACTIVE_USERS_DESCRIPTION, gauge(MetricNames.TRAINEE).getId().getDescription());
    }

    @Test
    void gauge_leeElValorActualDeLaBaseEnCadaLectura() {
        when(traineeDao.countActive()).thenReturn(3L, 2L);
        when(trainerDao.countActive()).thenReturn(5L);

        assertEquals(3.0, gauge(MetricNames.TRAINEE).value());
        // Segunda lectura: el gauge vuelve a consultar, no cachea (ej. se desactivo un trainee).
        assertEquals(2.0, gauge(MetricNames.TRAINEE).value());
        assertEquals(5.0, gauge(MetricNames.TRAINER).value());
    }
}
