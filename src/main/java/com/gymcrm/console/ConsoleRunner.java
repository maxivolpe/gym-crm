package com.gymcrm.console;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.Training;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.domain.User;
import com.gymcrm.facade.GymFacade;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Reemplazo del cuerpo del antiguo main(). Un {@link CommandLineRunner} es un bean que Spring
 * Boot ejecuta automaticamente una sola vez, cuando el contexto ya quedo completamente armado
 * (todos los beans creados, toda la autoconfiguracion aplicada). Ideal para una demo de
 * consola: no hay que pedir beans con getBean(), Spring inyecta el GymFacade.
 *
 * <p>El proposito de esta clase es DISPARAR los metodos de servicio anotados con las marker
 * annotations de AOP, para poder ver en consola la salida de LoggingAspect. La secuencia llama,
 * via GymFacade, a los tres metodos anotados de TraineeServiceImpl: {@code createTraineeProfile},
 * {@code updateTraineeProfile} y {@code getAllTrainees}.</p>
 */
@Component
public class ConsoleRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(ConsoleRunner.class);

    private final GymFacade gymFacade;

    public ConsoleRunner(GymFacade gymFacade) {
        this.gymFacade = gymFacade;
    }

    @Override
    public void run(String... args) {
        log.info("=== Trainees precargados desde el archivo semilla ===");
        gymFacade.listTrainees().forEach(trainee -> log.info("{}", trainee));

        log.info("=== Alta de un nuevo Trainee ===");
        Trainee newTrainee = gymFacade.createTrainee("Laura", "Perez",
                LocalDate.of(1999, 3, 12), "Av. Siempre Viva 742");
        log.info("Nuevo trainee creado: username={}", newTrainee.getUsername());
        handOverCredentials("Trainee", newTrainee);

        log.info("=== Actualizacion del perfil del Trainee ===");
        Trainee updatedTrainee = gymFacade.updateTrainee(newTrainee.getUserId(), "Laura", "Gomez",
                LocalDate.of(1999, 3, 12), "Calle Nueva 100", true);
        log.info("Trainee actualizado: {}", updatedTrainee);

        log.info("=== Alta de un nuevo Trainer ===");
        Trainer newTrainer = gymFacade.createTrainer("Carlos", "Diaz", TrainingType.FITNESS);
        log.info("Nuevo trainer creado: username={}", newTrainer.getUsername());
        handOverCredentials("Trainer", newTrainer);

        log.info("=== Agenda de un Training ===");
        Training training = gymFacade.scheduleTraining(newTrainee.getUserId(), newTrainer.getUserId(),
                "Sesion de induccion", TrainingType.FITNESS, LocalDate.now().plusDays(2), 60);
        log.info("Training agendado: {}", training);

        log.info("=== Todos los trainings ===");
        gymFacade.listTrainings().forEach(trainingItem -> log.info("{}", trainingItem));
    }

    /**
     * "Mecanismo controlado" para entregar las credenciales recien generadas: escribe directo a
     * consola (System.out), NUNCA al logging. Los logs se archivan y los lee mucha gente; una
     * password no debe vivir ahi. Es la unica ventana donde se ve el password: despues,
     * User#toString() lo enmascara como "****".
     */
    private void handOverCredentials(String role, User user) {
        System.out.printf("[credenciales de alta - mostrar una sola vez] %s -> username=%s / password=%s%n",
                role, user.getUsername(), user.getPassword());
    }
}
