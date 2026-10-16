package com.gymcrm.dao;

import com.gymcrm.domain.Training;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Implementacion de {@link TrainingDao} sobre Hibernate/JPA. Training solo admite create/select
 * (no update ni delete individual: los borrados llegan en cascada al eliminar el Trainee dueño).
 * Las consultas por criterios (reqs 14/15) arman el JPQL dinamicamente segun que filtros vengan.
 */
@Repository
public class TrainingDaoImpl implements TrainingDao {

    private static final Logger log = LoggerFactory.getLogger(TrainingDaoImpl.class);

    @PersistenceContext
    private EntityManager em;

    @Override
    public Training create(Training training) {
        em.persist(training);
        log.info("Training creado: id={}, trainee={}, trainer={}",
                training.getId(),
                training.getTrainee() != null ? training.getTrainee().getId() : null,
                training.getTrainer() != null ? training.getTrainer().getId() : null);
        return training;
    }

    @Override
    public Optional<Training> findById(Long id) {
        return Optional.ofNullable(em.find(Training.class, id));
    }

    @Override
    public List<Training> findAll() {
        return em.createQuery("select t from Training t", Training.class).getResultList();
    }

    @Override
    public List<Training> findByTraineeCriteria(String traineeUsername, LocalDate fromDate, LocalDate toDate,
                                                String trainerName, String trainingTypeName) {
        StringBuilder jpql = new StringBuilder(
                "select t from Training t where t.trainee.user.username = :traineeUsername");
        if (fromDate != null) {
            jpql.append(" and t.trainingDate >= :fromDate");
        }
        if (toDate != null) {
            jpql.append(" and t.trainingDate <= :toDate");
        }
        if (hasText(trainerName)) {
            jpql.append(" and lower(concat(t.trainer.user.firstName, ' ', t.trainer.user.lastName))"
                    + " like :trainerName");
        }
        if (hasText(trainingTypeName)) {
            jpql.append(" and t.trainingType.name = :trainingTypeName");
        }
        jpql.append(" order by t.trainingDate");

        TypedQuery<Training> query = em.createQuery(jpql.toString(), Training.class)
                .setParameter("traineeUsername", traineeUsername);
        if (fromDate != null) {
            query.setParameter("fromDate", fromDate);
        }
        if (toDate != null) {
            query.setParameter("toDate", toDate);
        }
        if (hasText(trainerName)) {
            query.setParameter("trainerName", contains(trainerName));
        }
        if (hasText(trainingTypeName)) {
            query.setParameter("trainingTypeName", trainingTypeName);
        }
        return query.getResultList();
    }

    @Override
    public List<Training> findByTrainerCriteria(String trainerUsername, LocalDate fromDate, LocalDate toDate,
                                                String traineeName) {
        StringBuilder jpql = new StringBuilder(
                "select t from Training t where t.trainer.user.username = :trainerUsername");
        if (fromDate != null) {
            jpql.append(" and t.trainingDate >= :fromDate");
        }
        if (toDate != null) {
            jpql.append(" and t.trainingDate <= :toDate");
        }
        if (hasText(traineeName)) {
            jpql.append(" and lower(concat(t.trainee.user.firstName, ' ', t.trainee.user.lastName))"
                    + " like :traineeName");
        }
        jpql.append(" order by t.trainingDate");

        TypedQuery<Training> query = em.createQuery(jpql.toString(), Training.class)
                .setParameter("trainerUsername", trainerUsername);
        if (fromDate != null) {
            query.setParameter("fromDate", fromDate);
        }
        if (toDate != null) {
            query.setParameter("toDate", toDate);
        }
        if (hasText(traineeName)) {
            query.setParameter("traineeName", contains(traineeName));
        }
        return query.getResultList();
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String contains(String value) {
        return "%" + value.trim().toLowerCase() + "%";
    }
}
