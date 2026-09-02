package com.gymcrm.dao;

import com.gymcrm.domain.Trainer;
import com.gymcrm.exception.EntityNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Analogo a {@link TraineeDaoImpl} pero para Trainer. El Trainer nunca se borra (el enunciado
 * solo pide create/update/select para este DAO), asi que no hay metodo delete.
 */
@Repository
public class TrainerDaoImpl implements TrainerDao {

    private static final Logger log = LoggerFactory.getLogger(TrainerDaoImpl.class);

    private Map<Long, Trainer> storage;
    private AtomicLong idSequence;

    @Autowired
    public void setStorage(@Qualifier("trainerStorage") Map<Long, Trainer> storage) {
        this.storage = storage;
        long maxExistingId = storage.keySet().stream()
                .mapToLong(Long::longValue)
                .max()
                .orElse(0L);
        this.idSequence = new AtomicLong(maxExistingId);
        log.debug("TrainerDao inicializado con {} registros existentes, proximo id sera {}",
                storage.size(), idSequence.get() + 1);
    }

    @Override
    public Trainer create(Trainer trainer) {
        long id = idSequence.incrementAndGet();
        trainer.setUserId(id);
        storage.put(id, trainer);
        log.info("Trainer creado: id={}, username={}", id, trainer.getUsername());
        return trainer;
    }

    @Override
    public Trainer update(Trainer trainer) {
        Long id = trainer.getUserId();
        if (!storage.containsKey(id)) {
            log.warn("Intento de actualizar un Trainer inexistente: id={}", id);
            throw new EntityNotFoundException("No existe Trainer con id " + id);
        }
        storage.put(id, trainer);
        log.info("Trainer actualizado: id={}, username={}", id, trainer.getUsername());
        return trainer;
    }

    @Override
    public Optional<Trainer> findById(Long id) {
        return Optional.ofNullable(storage.get(id));
    }

    @Override
    public Optional<Trainer> findByUsername(String username) {
        return storage.values().stream()
                .filter(t -> t.getUsername().equals(username))
                .findFirst();
    }

    @Override
    public List<Trainer> findAll() {
        return List.copyOf(storage.values());
    }

    @Override
    public boolean usernameExists(String username) {
        return findByUsername(username).isPresent();
    }
}
