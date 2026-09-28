package com.gymcrm.service;

import com.gymcrm.actuator.metrics.MetricNames;
import com.gymcrm.dao.TraineeDao;
import com.gymcrm.dao.TrainerDao;
import com.gymcrm.dao.TrainingDao;
import com.gymcrm.dao.TrainingTypeDao;
import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.Training;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.exception.AccessDeniedException;
import com.gymcrm.exception.EntityNotFoundException;
import com.gymcrm.util.Validations;
import io.micrometer.core.annotation.Timed;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * A diferencia de Trainee/Trainer, aca no se generan credenciales: un Training no es un usuario.
 * La responsabilidad propia de este servicio es autenticar al que agenda (Nota 2), validar los
 * campos (Nota 3) y resolver las tres referencias del registro (trainee, trainer y tipo) contra
 * la base antes de guardarlo.
 */
@Service
@Transactional
public class TrainingServiceImpl implements TrainingService {

    private static final Logger log = LoggerFactory.getLogger(TrainingServiceImpl.class);

    private final TrainingDao trainingDao;
    private final TraineeDao traineeDao;
    private final TrainerDao trainerDao;
    private final TrainingTypeDao trainingTypeDao;
    private final AuthenticationService authenticationService;

    public TrainingServiceImpl(TrainingDao trainingDao, TraineeDao traineeDao, TrainerDao trainerDao,
                               TrainingTypeDao trainingTypeDao, AuthenticationService authenticationService) {
        this.trainingDao = trainingDao;
        this.traineeDao = traineeDao;
        this.trainerDao = trainerDao;
        this.trainingTypeDao = trainingTypeDao;
        this.authenticationService = authenticationService;
    }

    @Override
    @Timed(value = MetricNames.TRAINING_CREATION, description = MetricNames.TRAINING_CREATION_DESCRIPTION)
    public Training createTraining(String username, String password, Long traineeId, Long trainerId,
                                    String trainingName, String trainingTypeName, LocalDate trainingDate,
                                    int trainingDurationMinutes) {
        authenticationService.authenticate(username, password);
        Validations.requireNotNull(traineeId, "traineeId");
        Validations.requireNotNull(trainerId, "trainerId");
        Validations.requireText(trainingName, "trainingName");
        Validations.requireText(trainingTypeName, "trainingType");
        Validations.requireNotNull(trainingDate, "trainingDate");
        Validations.requirePositive(trainingDurationMinutes, "trainingDuration");

        Trainee trainee = traineeDao.findById(traineeId)
                .orElseThrow(() -> new EntityNotFoundException("No existe Trainee con id " + traineeId));
        Trainer trainer = trainerDao.findById(trainerId)
                .orElseThrow(() -> new EntityNotFoundException("No existe Trainer con id " + trainerId));
        requireParticipant(username, trainee, trainer);
        TrainingType trainingType = trainingTypeDao.findByName(trainingTypeName)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Tipo de entrenamiento desconocido: " + trainingTypeName));

        Training training = new Training(trainee, trainer, trainingName, trainingType,
                trainingDate, trainingDurationMinutes);
        Training created = trainingDao.create(training);

        // Si el trainee todavia no tenia a este trainer entre los suyos, se lo agrega: el @ManyToMany
        // es un Set, asi que add() es idempotente. Trainee es el lado dueño -> se persiste la fila
        // en trainees_trainers al hacer flush.
        trainee.getTrainers().add(trainer);

        log.info("Training creado: '{}' entre trainee={} y trainer={}", trainingName, traineeId, trainerId);
        return created;
    }

    /**
     * Un training lo agendan las dos personas que participan de el: su trainee o su trainer. Sin
     * esta regla cualquier usuario autenticado podria cargar trainings entre terceros y el dato
     * (que despues aparece en los listados de ambos) perderia sentido. Corre despues de
     * autenticar: quien llama ya es un usuario valido, lo que se verifica aca es que sea parte.
     */
    private void requireParticipant(String caller, Trainee trainee, Trainer trainer) {
        boolean isTrainee = caller.equals(trainee.getUser().getUsername());
        boolean isTrainer = caller.equals(trainer.getUser().getUsername());
        if (!isTrainee && !isTrainer) {
            throw new AccessDeniedException(
                    "El usuario '" + caller + "' no es el trainee ni el trainer de este training");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<Training> getAllTrainings(String username, String password) {
        authenticationService.authenticate(username, password);
        return trainingDao.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Training> getTraineeTrainings(String username, String password, LocalDate fromDate,
                                              LocalDate toDate, String trainerName, String trainingTypeName) {
        authenticationService.authenticate(username, password);
        List<Training> result = trainingDao.findByTraineeCriteria(
                username, fromDate, toDate, trainerName, trainingTypeName);
        log.debug("Trainings del trainee {} segun criterios: {} resultado(s)", username, result.size());
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Training> getTrainerTrainings(String username, String password, LocalDate fromDate,
                                              LocalDate toDate, String traineeName) {
        authenticationService.authenticate(username, password);
        List<Training> result = trainingDao.findByTrainerCriteria(username, fromDate, toDate, traineeName);
        log.debug("Trainings del trainer {} segun criterios: {} resultado(s)", username, result.size());
        return result;
    }
}
