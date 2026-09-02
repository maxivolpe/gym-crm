package com.gymcrm.service;

import com.gymcrm.dao.TraineeDao;
import com.gymcrm.dao.TrainerDao;
import com.gymcrm.dao.TrainingDao;
import com.gymcrm.domain.Training;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.exception.EntityNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * A diferencia de Trainee/Trainer, aca no generamos credenciales: un Training no es un usuario.
 * En cambio, la responsabilidad propia de este Service es validar que el traineeId y el
 * trainerId que le pasan realmente existan antes de guardar el registro (si no, guardariamos una
 * referencia rota en el Map de trainings) — por eso depende tambien de TraineeDao y TrainerDao,
 * ademas de su propio TrainingDao.
 */
@Service
public class TrainingServiceImpl implements TrainingService {

    private static final Logger log = LoggerFactory.getLogger(TrainingServiceImpl.class);

    private final TrainingDao trainingDao;
    private final TraineeDao traineeDao;
    private final TrainerDao trainerDao;

    // Las tres dependencias son obligatorias -> constructor injection (final + imposible construir
    // el Service a medias). Mismo criterio que TraineeServiceImpl / TrainerServiceImpl.
    public TrainingServiceImpl(TrainingDao trainingDao, TraineeDao traineeDao, TrainerDao trainerDao) {
        this.trainingDao = trainingDao;
        this.traineeDao = traineeDao;
        this.trainerDao = trainerDao;
    }

    @Override
    public Training createTraining(Long traineeId, Long trainerId, String trainingName, TrainingType trainingType,
                                    LocalDate trainingDate, int trainingDurationMinutes) {
        traineeDao.findById(traineeId)
                .orElseThrow(() -> new EntityNotFoundException("No existe Trainee con id " + traineeId));
        trainerDao.findById(trainerId)
                .orElseThrow(() -> new EntityNotFoundException("No existe Trainer con id " + trainerId));

        Training training = new Training(traineeId, trainerId, trainingName, trainingType,
                trainingDate, trainingDurationMinutes);
        Training created = trainingDao.create(training);
        log.info("Training creado: '{}' entre trainee={} y trainer={}", trainingName, traineeId, trainerId);
        return created;
    }

    @Override
    public Optional<Training> getTrainingById(Long id) {
        return trainingDao.findById(id);
    }

    @Override
    public List<Training> getAllTrainings() {
        return trainingDao.findAll();
    }
}
