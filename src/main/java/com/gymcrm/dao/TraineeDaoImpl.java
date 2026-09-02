package com.gymcrm.dao;

import com.gymcrm.domain.Trainee;
import com.gymcrm.exception.EntityNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Implementacion en memoria de {@link TraineeDao}. No habla con ninguna base de datos: todo vive
 * en el Map "traineeStorage" que Spring nos inyecta (ver StorageConfig).
 *
 * <p>Por que @Autowired esta en el SETTER y no en el constructor: el enunciado pide
 * explicitamente que el storage se inyecte en los DAOs "usando autowiring" y reserva la
 * inyeccion por constructor para el unico punto donde es obligatoria (Services -> Facade). Es
 * una eleccion pedagogica del ejercicio: tu resumen recomienda constructor para dependencias
 * obligatorias, pero aca el objetivo es practicar los dos mecanismos de forma deliberada.</p>
 */
@Repository
public class TraineeDaoImpl implements TraineeDao {

    private static final Logger log = LoggerFactory.getLogger(TraineeDaoImpl.class);

    private Map<Long, Trainee> storage;
    private AtomicLong idSequence;

    @Autowired
    public void setStorage(@Qualifier("traineeStorage") Map<Long, Trainee> storage) {
        this.storage = storage;
        // El storage puede llegar pre-cargado con datos semilla (ver StorageInitializer), asi que
        // el contador de IDs nuevos tiene que arrancar despues del ID mas alto ya presente, y no
        // en un numero fijo, para no pisar registros existentes.
        long maxExistingId = storage.keySet().stream()
                .mapToLong(Long::longValue)
                .max()
                .orElse(0L);
        this.idSequence = new AtomicLong(maxExistingId);
        log.debug("TraineeDao inicializado con {} registros existentes, proximo id sera {}",
                storage.size(), idSequence.get() + 1);
    }

    @Override
    public Trainee create(Trainee trainee) {
        long id = idSequence.incrementAndGet();
        trainee.setUserId(id);
        storage.put(id, trainee);
        log.info("Trainee creado: id={}, username={}", id, trainee.getUsername());
        return trainee;
    }

    @Override
    public Trainee update(Trainee trainee) {
        Long id = trainee.getUserId();
        if (!storage.containsKey(id)) {
            log.warn("Intento de actualizar un Trainee inexistente: id={}", id);
            throw new EntityNotFoundException("No existe Trainee con id " + id);
        }
        storage.put(id, trainee);
        log.info("Trainee actualizado: id={}, username={}", id, trainee.getUsername());
        return trainee;
    }

    @Override
    public void delete(Long id) {
        Trainee removed = storage.remove(id);
        if (removed == null) {
            log.warn("Intento de borrar un Trainee inexistente: id={}", id);
            throw new EntityNotFoundException("No existe Trainee con id " + id);
        }
        log.info("Trainee eliminado: id={}", id);
    }

    @Override
    public Optional<Trainee> findById(Long id) {
        return Optional.ofNullable(storage.get(id));
    }

    @Override
    public Optional<Trainee> findByUsername(String username) {
        return storage.values().stream()
                .filter(t -> t.getUsername().equals(username))
                .findFirst();
    }

    @Override
    public List<Trainee> findAll() {
        return List.copyOf(storage.values());
    }

    @Override
    public boolean usernameExists(String username) {
        return findByUsername(username).isPresent();
    }
}
