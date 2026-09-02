package com.gymcrm;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Training;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.facade.GymFacade;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A diferencia de los tests unitarios (que prueban una clase aislada con mocks), este levanta el
 * ApplicationContext REAL de Spring Boot, tal como en el arranque de {@link GymCrmApplication}.
 * Sirve para detectar errores que un test unitario no ve: un bean que Spring no logra resolver,
 * el archivo semilla que no se encuentra, un aspecto que rompe el proxy de un servicio, etc.
 *
 * <p>{@code @SpringBootTest} sin argumentos busca hacia arriba la clase
 * {@code @SpringBootConfiguration} (nuestro {@link GymCrmApplication}) y con ella arma el
 * contexto completo. Reemplaza al antiguo {@code @SpringJUnitConfig(AppConfig.class)}, que
 * apuntaba a una clase de configuracion que ya no existe.</p>
 */
@SpringBootTest
class GymCrmIntegrationTest {

    @Autowired
    private GymFacade gymFacade;

    @Test
    void elContextoLevantaYElFacadeQuedaCompletamenteEnsamblado() {
        assertNotNull(gymFacade);
    }

    @Test
    void losTraineesSemillaSeCargaronDesdeElArchivo() {
        List<Trainee> trainees = gymFacade.listTrainees();

        assertFalse(trainees.isEmpty());
        assertTrue(trainees.stream().anyMatch(t -> "John.Doe".equals(t.getUsername())));
    }

    @Test
    void flujoCompleto_crearTraineeYTrainerYAgendarUnTraining() {
        Trainee trainee = gymFacade.createTrainee("Integration", "Test",
                LocalDate.of(1995, 6, 15), "Direccion de prueba");
        var trainer = gymFacade.createTrainer("Coach", "Test", TrainingType.CARDIO);

        assertEquals("Integration.Test", trainee.getUsername());
        assertEquals(10, trainee.getPassword().length());

        Training training = gymFacade.scheduleTraining(trainee.getUserId(), trainer.getUserId(),
                "Sesion de integracion", TrainingType.CARDIO, LocalDate.now().plusDays(1), 40);

        assertEquals(trainee.getUserId(), training.getTraineeId());
        assertEquals(trainer.getUserId(), training.getTrainerId());
    }
}
