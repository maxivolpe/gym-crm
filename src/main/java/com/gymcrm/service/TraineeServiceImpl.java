package com.gymcrm.service;

import com.gymcrm.aspect.EnableArgumentLogging;
import com.gymcrm.aspect.EnableExecutionTimeLogging;
import com.gymcrm.aspect.EnableReturnValueLogging;
import com.gymcrm.dao.TraineeDao;
import com.gymcrm.domain.Trainee;
import com.gymcrm.exception.EntityNotFoundException;
import com.gymcrm.util.CredentialsGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Logica de negocio para Trainee: aca vive el "como se arma un perfil", mientras que
 * {@link TraineeDao} solo sabe "como se guarda".
 *
 * <p>Las dependencias obligatorias se inyectan por CONSTRUCTOR: quedan {@code final} (nadie las
 * cambia despues), es imposible crear el Service sin ellas, y el constructor es la lista explicita
 * de lo que esta clase necesita. Al haber un unico constructor, Spring lo usa para el autowiring
 * sin que haga falta {@code @Autowired}.</p>
 */
@Service
public class TraineeServiceImpl implements TraineeService {

    private static final Logger log = LoggerFactory.getLogger(TraineeServiceImpl.class);

    private final TraineeDao traineeDao;
    private final CredentialsGenerator credentialsGenerator;

    public TraineeServiceImpl(TraineeDao traineeDao, CredentialsGenerator credentialsGenerator) {
        this.traineeDao = traineeDao;
        this.credentialsGenerator = credentialsGenerator;
    }

    @Override
    @EnableArgumentLogging
    @EnableReturnValueLogging
    @EnableExecutionTimeLogging
    public Trainee createTraineeProfile(String firstName, String lastName, LocalDate dateOfBirth, String address) {
        String username = credentialsGenerator.generateUsername(firstName, lastName);
        String password = credentialsGenerator.generatePassword();
        Trainee trainee = new Trainee(firstName, lastName, username, password, true, dateOfBirth, address);
        Trainee created = traineeDao.create(trainee);
        log.info("Perfil de trainee creado para {} {} (username={})", firstName, lastName, username);
        return created;
    }

    @Override
    @EnableArgumentLogging
    @EnableExecutionTimeLogging
    public Trainee updateTraineeProfile(Long id, String firstName, String lastName, LocalDate dateOfBirth,
                                         String address, boolean active) {
        Trainee existing = traineeDao.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("No existe Trainee con id " + id));

        // El DAO en memoria guarda la referencia directa: "existing" ES el mismo objeto que vive
        // dentro del Map. Si le hicieramos setX(...) aca, el storage quedaria modificado ANTES de
        // llamar a update() (y quedaria modificado igual aunque despues fallara una validacion).
        // Para no depender de ese efecto colateral, armamos un objeto nuevo y dejamos que el DAO
        // reemplace el guardado. username y password no cambian en un update de perfil (se generan
        // una sola vez al crear la cuenta), asi que se copian tal cual desde el existente.
        Trainee updated = new Trainee();
        updated.setUserId(existing.getUserId());
        updated.setUsername(existing.getUsername());
        updated.setPassword(existing.getPassword());
        updated.setFirstName(firstName);
        updated.setLastName(lastName);
        updated.setDateOfBirth(dateOfBirth);
        updated.setAddress(address);
        updated.setActive(active);

        Trainee saved = traineeDao.update(updated);
        log.info("Perfil de trainee actualizado: id={}", id);
        return saved;
    }

    @Override
    public void deleteTraineeProfile(Long id) {
        traineeDao.delete(id);
        log.info("Perfil de trainee eliminado: id={}", id);
    }

    @Override
    public Optional<Trainee> getTraineeById(Long id) {
        return traineeDao.findById(id);
    }

    @Override
    public Optional<Trainee> getTraineeByUsername(String username) {
        return traineeDao.findByUsername(username);
    }

    @Override
    @EnableReturnValueLogging
    @EnableExecutionTimeLogging
    public List<Trainee> getAllTrainees() {
        return traineeDao.findAll();
    }
}
