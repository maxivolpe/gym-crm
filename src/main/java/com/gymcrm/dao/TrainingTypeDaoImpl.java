package com.gymcrm.dao;

import com.gymcrm.domain.TrainingType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Implementacion de {@link TrainingTypeDao} sobre Hibernate/JPA. Solo consultas: nunca persiste ni
 * borra (el catalogo se siembra una unica vez en {@code import.sql}).
 */
@Repository
public class TrainingTypeDaoImpl implements TrainingTypeDao {

    @PersistenceContext
    private EntityManager em;

    @Override
    public Optional<TrainingType> findById(Long id) {
        return Optional.ofNullable(em.find(TrainingType.class, id));
    }

    @Override
    public Optional<TrainingType> findByName(String name) {
        return em.createQuery(
                        "select tt from TrainingType tt where tt.name = :name", TrainingType.class)
                .setParameter("name", name)
                .getResultStream()
                .findFirst();
    }

    @Override
    public List<TrainingType> findAll() {
        return em.createQuery("select tt from TrainingType tt order by tt.id", TrainingType.class)
                .getResultList();
    }

    @Override
    public long count() {
        return em.createQuery("select count(tt) from TrainingType tt", Long.class).getSingleResult();
    }
}
