package com.gymcrm.dao;

import com.gymcrm.domain.Training;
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
 * Analogo a los otros dos DAOs. Training solo admite create/select (no update ni delete),
 * asi que la interfaz {@link TrainingDao} es la mas chica de las tres.
 */
@Repository
public class TrainingDaoImpl implements TrainingDao {

    private static final Logger log = LoggerFactory.getLogger(TrainingDaoImpl.class);

    private Map<Long, Training> storage;
    private AtomicLong idSequence;

    @Autowired
    public void setStorage(@Qualifier("trainingStorage") Map<Long, Training> storage) {
        this.storage = storage;
        long maxExistingId = storage.keySet().stream()
                .mapToLong(Long::longValue)
                .max()
                .orElse(0L);
        this.idSequence = new AtomicLong(maxExistingId);
        log.debug("TrainingDao inicializado con {} registros existentes, proximo id sera {}",
                storage.size(), idSequence.get() + 1);
    }

    @Override
    public Training create(Training training) {
        long id = idSequence.incrementAndGet();
        training.setTrainingId(id);
        storage.put(id, training);
        log.info("Training creado: id={}, traineeId={}, trainerId={}",
                id, training.getTraineeId(), training.getTrainerId());
        return training;
    }

    @Override
    public Optional<Training> findById(Long id) {
        return Optional.ofNullable(storage.get(id));
    }

    @Override
    public List<Training> findAll() {
        return List.copyOf(storage.values());
    }
}
