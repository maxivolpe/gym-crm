package com.gymcrm.service;

import com.gymcrm.dao.TrainerDao;
import com.gymcrm.dao.TrainingTypeDao;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.domain.User;
import com.gymcrm.exception.ConflictException;
import com.gymcrm.exception.EntityNotFoundException;
import com.gymcrm.exception.ValidationException;
import com.gymcrm.util.CredentialsGenerator;
import com.gymcrm.util.Validations;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Analogo a {@link TraineeServiceImpl} pero para Trainer (sin delete: el enunciado no lo pide).
 * Autenticacion (Nota 2) + validacion de obligatorios (Nota 3), y resolucion del nombre de la
 * especialidad contra {@link TrainingTypeDao}.
 */
@Service
@Transactional
public class TrainerServiceImpl implements TrainerService {

    private static final Logger log = LoggerFactory.getLogger(TrainerServiceImpl.class);

    private final TrainerDao trainerDao;
    private final TrainingTypeDao trainingTypeDao;
    private final CredentialsGenerator credentialsGenerator;
    private final AuthenticationService authenticationService;

    public TrainerServiceImpl(TrainerDao trainerDao, TrainingTypeDao trainingTypeDao,
                              CredentialsGenerator credentialsGenerator,
                              AuthenticationService authenticationService) {
        this.trainerDao = trainerDao;
        this.trainingTypeDao = trainingTypeDao;
        this.credentialsGenerator = credentialsGenerator;
        this.authenticationService = authenticationService;
    }

    @Override
    public Trainer createTrainerProfile(String firstName, String lastName, String specializationName) {
        Validations.requireText(firstName, "firstName");
        Validations.requireText(lastName, "lastName");
        Validations.requireText(specializationName, "specialization");

        TrainingType specialization = resolveType(specializationName);
        String username = credentialsGenerator.generateUsername(firstName, lastName);
        String password = credentialsGenerator.generatePassword();
        User user = new User(firstName, lastName, username, password, true);
        Trainer trainer = new Trainer(user, specialization);
        Trainer created = trainerDao.create(trainer);
        log.info("Perfil de trainer creado para {} {} (username={})", firstName, lastName, username);
        return created;
    }

    @Override
    public Trainer updateTrainerProfile(String username, String password, Long id, String firstName,
                                         String lastName, String specializationName, boolean active) {
        authenticationService.authenticate(username, password);
        Validations.requireNotNull(id, "id");
        Validations.requireText(firstName, "firstName");
        Validations.requireText(lastName, "lastName");
        Validations.requireText(specializationName, "specialization");

        Trainer existing = trainerDao.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("No existe Trainer con id " + id));
        TrainingType specialization = resolveType(specializationName);

        User user = existing.getUser();
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setActive(active);
        existing.setSpecialization(specialization);

        Trainer saved = trainerDao.update(existing);
        log.info("Perfil de trainer actualizado: id={}", id);
        return saved;
    }

    @Override
    public void setTrainerActive(String username, String password, boolean active) {
        authenticationService.authenticate(username, password);
        Trainer trainer = trainerDao.findByUsername(username)
                .orElseThrow(() -> new EntityNotFoundException("No existe Trainer con username " + username));

        // ConflictException (409), no ValidationException (400): ver TraineeServiceImpl.setTraineeActive.
        if (trainer.getUser().isActive() == active) {
            throw new ConflictException(
                    "El trainer ya esta " + (active ? "activo" : "inactivo"));
        }
        trainer.getUser().setActive(active);
        log.info("Trainer username={} paso a active={}", username, active);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Trainer> getTrainerByUsername(String username, String password) {
        authenticationService.authenticate(username, password);
        return trainerDao.findByUsername(username);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Trainer> findByUsername(String username) {
        return trainerDao.findByUsername(username);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Trainer> getAllTrainers(String username, String password) {
        authenticationService.authenticate(username, password);
        return trainerDao.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Trainer> getUnassignedTrainers(String traineeUsername, String password) {
        authenticationService.authenticate(traineeUsername, password);
        List<Trainer> result = trainerDao.findNotAssignedToTrainee(traineeUsername);
        log.debug("Trainers no asignados al trainee {}: {}", traineeUsername, result.size());
        return result;
    }

    private TrainingType resolveType(String specializationName) {
        return trainingTypeDao.findByName(specializationName)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Tipo de entrenamiento desconocido: " + specializationName));
    }
}
