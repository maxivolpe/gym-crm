package com.gymcrm.service;

import com.gymcrm.dao.TrainerDao;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.exception.EntityNotFoundException;
import com.gymcrm.util.CredentialsGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * Analogo a {@link TraineeServiceImpl} pero para Trainer (sin delete: el enunciado no lo pide).
 * Dependencias obligatorias por constructor injection, mismo criterio que en {@link TraineeServiceImpl}.
 */
@Service
public class TrainerServiceImpl implements TrainerService {

    private static final Logger log = LoggerFactory.getLogger(TrainerServiceImpl.class);

    private final TrainerDao trainerDao;
    private final CredentialsGenerator credentialsGenerator;

    public TrainerServiceImpl(TrainerDao trainerDao, CredentialsGenerator credentialsGenerator) {
        this.trainerDao = trainerDao;
        this.credentialsGenerator = credentialsGenerator;
    }

    @Override
    public Trainer createTrainerProfile(String firstName, String lastName, TrainingType specialization) {
        String username = credentialsGenerator.generateUsername(firstName, lastName);
        String password = credentialsGenerator.generatePassword();
        Trainer trainer = new Trainer(firstName, lastName, username, password, true, specialization);
        Trainer created = trainerDao.create(trainer);
        log.info("Perfil de trainer creado para {} {} (username={})", firstName, lastName, username);
        return created;
    }

    @Override
    public Trainer updateTrainerProfile(Long id, String firstName, String lastName,
                                         TrainingType specialization, boolean active) {
        Trainer existing = trainerDao.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("No existe Trainer con id " + id));

        // Mismo criterio que en TraineeServiceImpl#updateTraineeProfile: no mutamos el objeto que
        // devuelve el DAO (es la referencia viva del Map), armamos uno nuevo y que el DAO reemplace
        // el guardado. username y password no cambian en un update de perfil: se copian tal cual.
        Trainer updated = new Trainer();
        updated.setUserId(existing.getUserId());
        updated.setUsername(existing.getUsername());
        updated.setPassword(existing.getPassword());
        updated.setFirstName(firstName);
        updated.setLastName(lastName);
        updated.setSpecialization(specialization);
        updated.setActive(active);

        Trainer saved = trainerDao.update(updated);
        log.info("Perfil de trainer actualizado: id={}", id);
        return saved;
    }

    @Override
    public Optional<Trainer> getTrainerById(Long id) {
        return trainerDao.findById(id);
    }

    @Override
    public Optional<Trainer> getTrainerByUsername(String username) {
        return trainerDao.findByUsername(username);
    }

    @Override
    public List<Trainer> getAllTrainers() {
        return trainerDao.findAll();
    }
}
