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
import com.gymcrm.integration.workload.TrainerWorkloadNotifier;
import com.gymcrm.integration.workload.WorkloadAction;
import com.gymcrm.integration.workload.WorkloadNotice;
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
 * {@code readOnly}. Los create/update validan campos obligatorios con {@link Validations} (Nota 3).
 * La autenticacion ya no se hace aca: la resuelve Spring Security antes de llegar al controller.
 */
@Service
@Transactional
public class TraineeServiceImpl implements TraineeService {

    private static final Logger log = LoggerFactory.getLogger(TraineeServiceImpl.class);

    private final TraineeDao traineeDao;
    private final TrainerDao trainerDao;
    private final UserFactory userFactory;
    private final TrainerWorkloadNotifier workloadNotifier;

    public TraineeServiceImpl(TraineeDao traineeDao, TrainerDao trainerDao, UserFactory userFactory,
                              TrainerWorkloadNotifier workloadNotifier) {
        this.traineeDao = traineeDao;
        this.trainerDao = trainerDao;
        this.userFactory = userFactory;
        this.workloadNotifier = workloadNotifier;
    }

    @Override
    @EnableArgumentLogging
    @EnableReturnValueLogging
    @EnableExecutionTimeLogging
    @Counted(value = MetricNames.REGISTRATIONS, description = MetricNames.REGISTRATIONS_DESCRIPTION,
            extraTags = {MetricNames.TAG_TYPE, MetricNames.TRAINEE})
    public Registered<Trainee> createTraineeProfile(String firstName, String lastName, LocalDate dateOfBirth,
                                                    String address) {
        Validations.requireText(firstName, "firstName");
        Validations.requireText(lastName, "lastName");

        Registered<User> newUser = userFactory.newUser(firstName, lastName);
        Trainee created = traineeDao.create(new Trainee(newUser.profile(), dateOfBirth, address));
        log.info("Perfil de trainee creado para {} {} (username={})", firstName, lastName,
                newUser.profile().getUsername());
        return new Registered<>(created, newUser.rawPassword());
    }

    @Override
    @EnableExecutionTimeLogging
    public Trainee updateTraineeProfile(Long id, String firstName, String lastName, LocalDate dateOfBirth,
                                        String address, boolean active) {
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
    public void setTraineeActive(String username, boolean active) {
        Trainee trainee = findOrThrow(username);

        // No idempotente (Nota 9): la regla (y su ConflictException/409) vive en User, compartida con Trainer.
        trainee.getUser().changeActiveStatus(active);
        log.info("Trainee username={} paso a active={}", username, active);
    }

    @Override
    public void deleteTraineeProfile(String username) {
        Trainee trainee = findOrThrow(username);

        // Borrar un trainee borra en cascada todos sus trainings (Nota 7), y esa es la UNICA forma en que un
        // training desaparece en gym-crm. Cada uno resta horas a su trainer en el microservicio, asi que los
        // avisos se arman ANTES del borrado, mientras las entidades siguen accesibles.
        List<WorkloadNotice> notices = trainee.getTrainings().stream()
                .map(training -> WorkloadNotice.of(training, WorkloadAction.DELETE))
                .toList();

        traineeDao.delete(trainee.getId());
        // Despues del borrado (y de su flush): un error de base se detecta antes de tocar al microservicio. Si
        // algun aviso falla, la excepcion revierte el borrado y se compensan los avisos ya entregados.
        workloadNotifier.send(notices);
        log.info("Perfil de trainee eliminado: username={} ({} training(s) avisados al workload)", username,
                notices.size());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Trainee> getTraineeByUsername(String username) {
        return traineeDao.findByUsername(username);
    }

    @Override
    @EnableReturnValueLogging
    @EnableExecutionTimeLogging
    @Transactional(readOnly = true)
    public List<Trainee> getAllTrainees() {
        return traineeDao.findAll();
    }

    @Override
    public List<Trainer> updateTraineeTrainers(String username, List<Long> trainerIds) {
        Validations.requireNotNull(trainerIds, "trainerIds");

        Trainee trainee = findOrThrow(username);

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

    private Trainee findOrThrow(String username) {
        return traineeDao.findByUsername(username)
                .orElseThrow(() -> new EntityNotFoundException("No existe Trainee con username " + username));
    }
}
