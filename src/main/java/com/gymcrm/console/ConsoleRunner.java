package com.gymcrm.console;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.Training;
import com.gymcrm.domain.User;
import com.gymcrm.exception.AuthenticationException;
import com.gymcrm.exception.ConflictException;
import com.gymcrm.facade.GymFacade;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

/**
 * Reemplazo del cuerpo del antiguo main(). Un {@link CommandLineRunner} es un bean que Spring Boot
 * ejecuta automaticamente una sola vez, cuando el contexto ya quedo completamente armado.
 *
 * <p>Proposito: DISPARAR los metodos de servicio anotados con las marker annotations de AOP para
 * ver en consola la salida de {@code LoggingAspect}, y ejercitar el camino completo hasta Hibernate
 * (persist / merge / query sobre H2) pasando por el gate de autenticacion de la Nota 2.</p>
 *
 * <p>Desde el modulo REST esta demo es OPT-IN ({@code gymcrm.console-demo=true}) y viene apagada:
 * siembra datos extra en la base y muestra por consola las credenciales que genera, algo que una
 * API no deberia hacer en cada arranque.</p>
 */
@Component
@ConditionalOnProperty(name = "gymcrm.console-demo", havingValue = "true")
public class ConsoleRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(ConsoleRunner.class);

    // Usuario sembrado por import.sql, usado para las operaciones de consulta de la demo.
    private static final String SEED_USERNAME = "John.Doe";
    private static final String SEED_PASSWORD = "aB3dE9fG1h";

    private final GymFacade gymFacade;

    public ConsoleRunner(GymFacade gymFacade) {
        this.gymFacade = gymFacade;
    }

    @Override
    public void run(String... args) {
        log.info("=== Autenticacion (requerimientos 3/4) ===");
        User principal = gymFacade.authenticate(SEED_USERNAME, SEED_PASSWORD);
        log.info("Autenticado como {}", principal.getUsername());
        try {
            gymFacade.authenticate(SEED_USERNAME, "password-incorrecto");
        } catch (AuthenticationException e) {
            log.info("Intento con password erroneo rechazado, como se espera: {}", e.getMessage());
        }

        log.info("=== Trainees precargados (import.sql) ===");
        gymFacade.listTrainees(SEED_USERNAME, SEED_PASSWORD).forEach(trainee -> log.info("{}", trainee));

        log.info("=== Alta de un nuevo Trainee ===");
        Trainee newTrainee = gymFacade.createTrainee("Laura", "Perez",
                LocalDate.of(1999, 3, 12), "Av. Siempre Viva 742");
        String lauraUser = newTrainee.getUser().getUsername();
        String lauraPass = newTrainee.getUser().getPassword();
        log.info("Nuevo trainee creado: id={}, username={}", newTrainee.getId(), lauraUser);
        handOverCredentials("Trainee", newTrainee.getUser());

        log.info("=== Actualizacion del perfil del Trainee (autenticado como el mismo) ===");
        Trainee updatedTrainee = gymFacade.updateTrainee(lauraUser, lauraPass, newTrainee.getId(),
                "Laura", "Gomez", LocalDate.of(1999, 3, 12), "Calle Nueva 100", true);
        log.info("Trainee actualizado: {}", updatedTrainee);

        log.info("=== Cambio de password (requerimiento 7) ===");
        gymFacade.changePassword(lauraUser, lauraPass, "nuevaPass99");
        lauraPass = "nuevaPass99";
        log.info("Password cambiada; re-autenticacion con la nueva: {}",
                gymFacade.authenticate(lauraUser, lauraPass).getUsername());

        log.info("=== Activar / desactivar, no idempotente (requerimientos 11, Nota 6) ===");
        gymFacade.setTraineeActive(lauraUser, lauraPass, false);
        gymFacade.setTraineeActive(lauraUser, lauraPass, true);
        try {
            gymFacade.setTraineeActive(lauraUser, lauraPass, true);
        } catch (ConflictException e) {
            log.info("Segundo 'activar' rechazado (no idempotente): {}", e.getMessage());
        }

        log.info("=== Alta de un nuevo Trainer ===");
        Trainer newTrainer = gymFacade.createTrainer("Carlos", "Diaz", "FITNESS");
        log.info("Nuevo trainer creado: id={}, username={}",
                newTrainer.getId(), newTrainer.getUser().getUsername());
        handOverCredentials("Trainer", newTrainer.getUser());

        log.info("=== Agenda de un Training (auto-asocia trainer al trainee) ===");
        Training training = gymFacade.scheduleTraining(lauraUser, lauraPass, newTrainee.getId(),
                newTrainer.getId(), "Sesion de induccion", "FITNESS", LocalDate.now().plusDays(2), 60);
        log.info("Training agendado: {}", training);

        log.info("=== Trainings del trainee por criterios (requerimiento 14) ===");
        List<Training> filtered = gymFacade.listTraineeTrainings(lauraUser, lauraPass,
                LocalDate.now(), LocalDate.now().plusDays(30), "Carlos", "FITNESS");
        filtered.forEach(item -> log.info("{}", item));

        log.info("=== Trainers no asignados al trainee (requerimiento 17) ===");
        List<Trainer> unassigned = gymFacade.listUnassignedTrainers(lauraUser, lauraPass);
        unassigned.forEach(t -> log.info("no asignado: id={}, username={}", t.getId(), t.getUser().getUsername()));

        if (!unassigned.isEmpty()) {
            log.info("=== Actualizar lista de trainers del trainee (requerimiento 18) ===");
            List<Long> ids = unassigned.stream().map(Trainer::getId).toList();
            List<Trainer> nowAssigned = gymFacade.updateTraineeTrainers(lauraUser, lauraPass, ids);
            log.info("El trainee quedo con {} trainer(s) asignado(s)", nowAssigned.size());
        }

        log.info("=== Todos los trainings ===");
        gymFacade.listTrainings(SEED_USERNAME, SEED_PASSWORD).forEach(item -> log.info("{}", item));
    }

    /**
     * "Mecanismo controlado" para entregar las credenciales recien generadas: escribe directo a
     * consola (System.out), NUNCA al logging. Los logs se archivan y los lee mucha gente; una
     * password no debe vivir ahi. Es la unica ventana donde se ve el password: despues,
     * {@link User#toString()} lo enmascara como "****".
     */
    private void handOverCredentials(String role, User user) {
        System.out.printf("[credenciales de alta - mostrar una sola vez] %s -> username=%s / password=%s%n",
                role, user.getUsername(), user.getPassword());
    }
}
