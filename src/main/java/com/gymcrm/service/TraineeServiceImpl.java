package com.gymcrm.service;

import com.gymcrm.actuator.metrics.MetricNames;
import com.gymcrm.aspect.EnableArgumentLogging;
import com.gymcrm.aspect.EnableExecutionTimeLogging;
import com.gymcrm.aspect.EnableReturnValueLogging;
import com.gymcrm.dao.TraineeDao;
import com.gymcrm.dao.TrainerDao;
import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.User;
import com.gymcrm.exception.EntityNotFoundException;
import com.gymcrm.exception.ValidationException;
import com.gymcrm.util.CredentialsGenerator;
import com.gymcrm.util.Validations;
import io.micrometer.core.annotation.Counted;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Logica de negocio para Trainee. {@code @Transactional} a nivel de clase (Nota 15); lecturas
 * {@code readOnly}. Salvo el alta, todos los metodos empiezan autenticando (Nota 2) y los
 * create/update validan campos obligatorios con {@link Validations} (Nota 3).
 */
@Service
@Transactional
public class TraineeServiceImpl implements TraineeService {

    private static final Logger log = LoggerFactory.getLogger(TraineeServiceImpl.class);

    private final TraineeDao traineeDao;
    private final TrainerDao trainerDao;
    private final CredentialsGenerator credentialsGenerator;
    private final AuthenticationService authenticationService;

    public TraineeServiceImpl(TraineeDao traineeDao, TrainerDao trainerDao,
                              CredentialsGenerator credentialsGenerator,
                              AuthenticationService authenticationService) {
        this.traineeDao = traineeDao;
        this.trainerDao = trainerDao;
        this.credentialsGenerator = credentialsGenerator;
        this.authenticationService = authenticationService;
    }

    @Override
    @EnableArgumentLogging
    @EnableReturnValueLogging
    @EnableExecutionTimeLogging
    @Counted(value = MetricNames.REGISTRATIONS, description = MetricNames.REGISTRATIONS_DESCRIPTION,
            extraTags = {MetricNames.TAG_TYPE, MetricNames.TRAINEE})
    public Trainee createTraineeProfile(String firstName, String lastName, LocalDate dateOfBirth, String address) {
        Validations.requireText(firstName, "firstName");
        Validations.requireText(lastName, "lastName");

        String username = credentialsGenerator.generateUsername(firstName, lastName);
        String password = credentialsGenerator.generatePassword();
        User user = new User(firstName, lastName, username, password, true);
        Trainee trainee = new Trainee(user, dateOfBirth, address);
        Trainee created = traineeDao.create(trainee);
        log.info("Perfil de trainee creado para {} {} (username={})", firstName, lastName, username);
        return created;
    }

    @Override
    // Sin @EnableArgumentLogging: este metodo recibe el password en texto plano (username, password)
    // para autenticar, y LoggingAspect loguea los argumentos tal cual via Arrays.toString(...) sin
    // conocer nombres de parametro (a proposito, ver LoggingAspect). Anotarlo filtraria el password
    // real al log a nivel INFO. createTraineeProfile (sin credenciales) sigue demostrando este aspecto.
    @EnableExecutionTimeLogging
    public Trainee updateTraineeProfile(String username, String password, Long id, String firstName,
                                         String lastName, LocalDate dateOfBirth, String address, boolean active) {
        authenticationService.authenticate(username, password);
        Validations.requireNotNull(id, "id");
        Validations.requireText(firstName, "firstName");
        Validations.requireText(lastName, "lastName");

        Trainee existing = traineeDao.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("No existe Trainee con id " + id));

        // Entidad GESTIONADA: mutarla alcanza, el dirty-checking persiste al commit. username y
        // password no se tocan en un update de perfil (se generan una unica vez al crear la cuenta).
        User user = existing.getUser();
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setActive(active);
        existing.setDateOfBirth(dateOfBirth);
        existing.setAddress(address);

        Trainee saved = traineeDao.update(existing);
        log.info("Perfil de trainee actualizado: id={}", id);
        return saved;
    }

    @Override
    public void setTraineeActive(String username, String password, boolean active) {
        authenticationService.authenticate(username, password);
        Trainee trainee = traineeDao.findByUsername(username)
                .orElseThrow(() -> new EntityNotFoundException("No existe Trainee con username " + username));

        // No idempotente (Nota 9): la regla (y su ConflictException/409) vive en User, compartida con Trainer.
        trainee.getUser().changeActiveStatus(active);
        log.info("Trainee username={} paso a active={}", username, active);
    }

    @Override
    public void deleteTraineeProfile(String username, String password) {
        authenticationService.authenticate(username, password);
        Trainee trainee = traineeDao.findByUsername(username)
                .orElseThrow(() -> new EntityNotFoundException("No existe Trainee con username " + username));
        traineeDao.delete(trainee.getId());
        log.info("Perfil de trainee eliminado: username={}", username);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Trainee> getTraineeByUsername(String username, String password) {
        authenticationService.authenticate(username, password);
        return traineeDao.findByUsername(username);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Trainee> findByUsername(String username, String password, String targetUsername) {
        authenticationService.authenticate(username, password);
        return traineeDao.findByUsername(targetUsername);
    }

    @Override
    @EnableReturnValueLogging
    @EnableExecutionTimeLogging
    @Transactional(readOnly = true)
    public List<Trainee> getAllTrainees(String username, String password) {
        authenticationService.authenticate(username, password);
        return traineeDao.findAll();
    }

    @Override
    public List<Trainer> updateTraineeTrainers(String username, String password, List<Long> trainerIds) {
        authenticationService.authenticate(username, password);
        Validations.requireNotNull(trainerIds, "trainerIds");

        Trainee trainee = traineeDao.findByUsername(username)
                .orElseThrow(() -> new EntityNotFoundException("No existe Trainee con username " + username));

        Set<Trainer> nuevos = new HashSet<>();
        for (Long trainerId : trainerIds) {
            Trainer trainer = trainerDao.findById(trainerId)
                    .orElseThrow(() -> new EntityNotFoundException("No existe Trainer con id " + trainerId));
            nuevos.add(trainer);
        }

        // Trainee es el lado dueño del @ManyToMany: reemplazar la coleccion regenera las filas de
        // trainees_trainers al hacer flush.
        trainee.getTrainers().clear();
        trainee.getTrainers().addAll(nuevos);
        log.info("Lista de trainers del trainee username={} actualizada a {} entradas", username, nuevos.size());
        return new ArrayList<>(trainee.getTrainers());
    }
}
