package com.gymcrm;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.Training;
import com.gymcrm.domain.User;
import com.gymcrm.exception.AuthenticationException;
import com.gymcrm.facade.GymFacade;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Levanta el ApplicationContext REAL de Spring Boot (contenedor + AOP + capa JPA/Hibernate sobre
 * H2, esquema desde las {@code @Entity} y datos desde {@code import.sql}). Las operaciones pasan
 * por el gate de autenticacion (Nota 2) usando un usuario sembrado.
 */
@SpringBootTest
class GymCrmIntegrationTest {

    private static final String SEED_USERNAME = "John.Doe";
    private static final String SEED_PASSWORD = "aB3dE9fG1h";

    @Autowired
    private GymFacade gymFacade;

    @Test
    void elContextoLevantaYElFacadeQuedaCompletamenteEnsamblado() {
        assertNotNull(gymFacade);
    }

    @Test
    void authenticate_conSemilla_ok_yConPasswordErroneo_rechaza() {
        User principal = gymFacade.authenticate(SEED_USERNAME, SEED_PASSWORD);
        assertEquals(SEED_USERNAME, principal.getUsername());

        assertThrows(AuthenticationException.class,
                () -> gymFacade.authenticate(SEED_USERNAME, "no-es-la-password"));
    }

    @Test
    void listar_sinAutenticacion_esRechazado() {
        assertThrows(AuthenticationException.class,
                () -> gymFacade.listTrainees("nadie", "nada"));
    }

    @Test
    void losTraineesSemillaSeCargaronDesdeImportSql() {
        List<Trainee> trainees = gymFacade.listTrainees(SEED_USERNAME, SEED_PASSWORD);

        assertFalse(trainees.isEmpty());
        assertTrue(trainees.stream().anyMatch(t -> "John.Doe".equals(t.getUser().getUsername())));
    }

    @Test
    void flujoCompleto_crearTraineeYTrainerYAgendarUnTraining() {
        Trainee trainee = gymFacade.createTrainee("Integration", "Test",
                LocalDate.of(1995, 6, 15), "Direccion de prueba");
        Trainer trainer = gymFacade.createTrainer("Coach", "Test", "CARDIO");

        assertEquals("Integration.Test", trainee.getUser().getUsername());
        assertEquals(10, trainee.getUser().getPassword().length());

        Training training = gymFacade.scheduleTraining(
                trainee.getUser().getUsername(), trainee.getUser().getPassword(),
                trainee.getId(), trainer.getId(),
                "Sesion de integracion", "CARDIO", LocalDate.now().plusDays(1), 40);

        assertEquals(trainee.getId(), training.getTrainee().getId());
        assertEquals(trainer.getId(), training.getTrainer().getId());
    }

    @Test
    void changePassword_luegoAutenticaConLaNuevaYRechazaLaVieja() {
        Trainee t = gymFacade.createTrainee("Pass", "Change", LocalDate.of(1990, 1, 1), "x");
        String user = t.getUser().getUsername();
        String oldPw = t.getUser().getPassword();

        gymFacade.changePassword(user, oldPw, "flamante-password-1");

        assertEquals(user, gymFacade.authenticate(user, "flamante-password-1").getUsername());
        assertThrows(AuthenticationException.class, () -> gymFacade.authenticate(user, oldPw));
    }

    @Test
    void trainingsPorCriterios_delTraineeSemilla() {
        // Semilla: John.Doe tiene "Morning Fitness" (FITNESS) con el trainer Mike.
        List<Training> conMike = gymFacade.listTraineeTrainings(
                SEED_USERNAME, SEED_PASSWORD, null, null, "Mike", "FITNESS");
        assertFalse(conMike.isEmpty());
        assertTrue(conMike.stream().allMatch(tr -> "FITNESS".equals(tr.getTrainingType().getName())));

        assertTrue(gymFacade.listTraineeTrainings(
                SEED_USERNAME, SEED_PASSWORD, null, null, "NombreQueNoExiste", null).isEmpty());
    }

    @Test
    void unassignedTrainers_yLuegoActualizarLaLista() {
        // Un trainee propio para no perturbar el estado sembrado de otros tests.
        Trainee t = gymFacade.createTrainee("Mn", "Trainee", LocalDate.of(1990, 1, 1), "x");
        String user = t.getUser().getUsername();
        String pw = t.getUser().getPassword();

        List<Trainer> unassigned = gymFacade.listUnassignedTrainers(user, pw);
        assertFalse(unassigned.isEmpty(), "hay trainers activos sembrados sin asignar");

        List<Long> ids = unassigned.stream().map(Trainer::getId).toList();
        List<Trainer> nowAssigned = gymFacade.updateTraineeTrainers(user, pw, ids);

        assertEquals(ids.size(), nowAssigned.size());
        // Ya no quedan trainers activos sin asignar para este trainee.
        assertTrue(gymFacade.listUnassignedTrainers(user, pw).isEmpty());
    }
}
