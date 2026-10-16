package com.gymcrm;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.Training;
import com.gymcrm.exception.AuthenticationException;
import com.gymcrm.facade.GymFacade;
import com.gymcrm.security.jwt.IssuedToken;
import com.gymcrm.service.Registered;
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
 * H2, esquema desde las {@code @Entity} y datos desde {@code import.sql}) y ejercita los servicios a
 * traves del Facade. La autenticacion de la Nota 2 ya no esta en los servicios sino en la cadena de
 * filtros de Spring Security (ver SecurityIntegrationTest); aca se prueba el login, que emite el JWT.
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
    void login_conLaSemilla_emiteUnToken_yConPasswordErroneo_rechaza() {
        IssuedToken token = gymFacade.login(SEED_USERNAME, SEED_PASSWORD);
        assertNotNull(token.value());

        assertThrows(AuthenticationException.class, () -> gymFacade.login(SEED_USERNAME, "no-es-la-password"));
    }

    @Test
    void losTraineesSemillaSeCargaronDesdeImportSql() {
        List<Trainee> trainees = gymFacade.listTrainees();

        assertFalse(trainees.isEmpty());
        assertTrue(trainees.stream().anyMatch(t -> "John.Doe".equals(t.getUser().getUsername())));
    }

    @Test
    void flujoCompleto_crearTraineeYTrainerYAgendarUnTraining() {
        Registered<Trainee> registeredTrainee = gymFacade.createTrainee("Integration", "Test",
                LocalDate.of(1995, 6, 15), "Direccion de prueba");
        Trainee trainee = registeredTrainee.profile();
        Trainer trainer = gymFacade.createTrainer("Coach", "Test", "CARDIO").profile();

        assertEquals("Integration.Test", trainee.getUser().getUsername());
        assertEquals(10, registeredTrainee.rawPassword().length(), "el generador de password no cambio");
        assertTrue(trainee.getUser().getPassword().startsWith("$2"), "en la entidad queda el hash BCrypt");

        Training training = gymFacade.scheduleTraining(trainee.getUser().getUsername(),
                trainee.getId(), trainer.getId(),
                "Sesion de integracion", "CARDIO", LocalDate.now().plusDays(1), 40);

        assertEquals(trainee.getId(), training.getTrainee().getId());
        assertEquals(trainer.getId(), training.getTrainer().getId());
    }

    @Test
    void elPasswordGeneradoPermiteLoguearse_porqueSeVerificaContraElHash() {
        Registered<Trainee> registered = gymFacade.createTrainee("Hash", "Check", LocalDate.of(1990, 1, 1), "x");

        assertNotNull(gymFacade.login(registered.profile().getUser().getUsername(), registered.rawPassword()).value());
    }

    @Test
    void changePassword_luegoLoginConLaNuevaYRechazaLaVieja() {
        Registered<Trainee> registered = gymFacade.createTrainee("Pass", "Change", LocalDate.of(1990, 1, 1), "x");
        String user = registered.profile().getUser().getUsername();
        String oldPw = registered.rawPassword();

        gymFacade.changePassword(user, oldPw, "flamante-password-1");

        assertNotNull(gymFacade.login(user, "flamante-password-1").value());
        assertThrows(AuthenticationException.class, () -> gymFacade.login(user, oldPw));
    }

    @Test
    void trainingsPorCriterios_delTraineeSemilla() {
        // Semilla: John.Doe tiene "Morning Fitness" (FITNESS) con el trainer Mike.
        List<Training> conMike = gymFacade.listTraineeTrainings(SEED_USERNAME, null, null, "Mike", "FITNESS");
        assertFalse(conMike.isEmpty());
        assertTrue(conMike.stream().allMatch(tr -> "FITNESS".equals(tr.getTrainingType().getName())));

        assertTrue(gymFacade.listTraineeTrainings(SEED_USERNAME, null, null, "NombreQueNoExiste", null).isEmpty());
    }

    @Test
    void unassignedTrainers_yLuegoActualizarLaLista() {
        // Un trainee propio para no perturbar el estado sembrado de otros tests.
        Trainee t = gymFacade.createTrainee("Mn", "Trainee", LocalDate.of(1990, 1, 1), "x").profile();
        String user = t.getUser().getUsername();

        List<Trainer> unassigned = gymFacade.listUnassignedTrainers(user);
        assertFalse(unassigned.isEmpty(), "hay trainers activos sembrados sin asignar");

        List<Long> ids = unassigned.stream().map(Trainer::getId).toList();
        List<Trainer> nowAssigned = gymFacade.updateTraineeTrainers(user, ids);

        assertEquals(ids.size(), nowAssigned.size());
        // Ya no quedan trainers activos sin asignar para este trainee.
        assertTrue(gymFacade.listUnassignedTrainers(user).isEmpty());
    }
}
