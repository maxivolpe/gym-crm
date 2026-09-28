package com.gymcrm.actuator.health;

import com.gymcrm.dao.TrainingTypeDao;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.Status;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TrainingTypeCatalogHealthIndicatorTest {

    @Mock
    private TrainingTypeDao trainingTypeDao;

    @InjectMocks
    private TrainingTypeCatalogHealthIndicator indicator;

    @Test
    void health_conCatalogoCargado_esUpConLaCantidadDeTipos() {
        when(trainingTypeDao.count()).thenReturn(6L);

        Health health = indicator.health();

        assertEquals(Status.UP, health.getStatus());
        assertEquals(6L, health.getDetails().get("trainingTypes"));
    }

    @Test
    void health_conCatalogoVacio_esDownConElMotivo() {
        when(trainingTypeDao.count()).thenReturn(0L);

        Health health = indicator.health();

        assertEquals(Status.DOWN, health.getStatus());
        assertEquals(0L, health.getDetails().get("trainingTypes"));
        assertTrue(health.getDetails().containsKey("reason"));
    }

    @Test
    void health_siLaConsultaFalla_esDownConElError() {
        when(trainingTypeDao.count()).thenThrow(new IllegalStateException("tabla inexistente"));

        Health health = indicator.health();

        assertEquals(Status.DOWN, health.getStatus());
        assertTrue(health.getDetails().get("error").toString().contains("IllegalStateException"));
    }
}
