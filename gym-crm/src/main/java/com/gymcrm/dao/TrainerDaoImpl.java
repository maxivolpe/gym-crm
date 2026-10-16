package com.gymcrm.dao;

import com.gymcrm.domain.Trainer;
import com.gymcrm.exception.EntityNotFoundException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Implementacion de {@link TrainerDao} sobre Hibernate/JPA. Analoga a {@link TraineeDaoImpl}, pero
 * el Trainer nunca se borra (el enunciado solo pide create/update/select para este DAO), asi que
 * no hay metodo {@code delete}.
 */
@Repository
public class TrainerDaoImpl implements TrainerDao {

    private static final Logger log = LoggerFactory.getLogger(TrainerDaoImpl.class);

    @PersistenceContext
    private EntityManager em;

    @Override
    public Trainer create(Trainer trainer) {
        em.persist(trainer);
        log.info("Trainer creado: id={}, username={}", trainer.getId(), trainer.getUser().getUsername());
        return trainer;
    }

    @Override
    public Trainer update(Trainer trainer) {
        Long id = trainer.getId();
        if (id == null || em.find(Trainer.class, id) == null) {
            log.warn("Intento de actualizar un Trainer inexistente: id={}", id);
            throw new EntityNotFoundException("No existe Trainer con id " + id);
        }
        Trainer merged = em.merge(trainer);
        log.info("Trainer actualizado: id={}", merged.getId());
        return merged;
    }

    @Override
    public Optional<Trainer> findById(Long id) {
        return Optional.ofNullable(em.find(Trainer.class, id));
    }

    @Override
    public Optional<Trainer> findByUsername(String username) {
        return em.createQuery(
                        "select t from Trainer t where t.user.username = :username", Trainer.class)
                .setParameter("username", username)
                .getResultStream()
                .findFirst();
    }

    @Override
    public List<Trainer> findAll() {
        return em.createQuery("select t from Trainer t", Trainer.class).getResultList();
    }

    @Override
    public boolean usernameExists(String username) {
        Long count = em.createQuery(
                        "select count(t) from Trainer t where t.user.username = :username", Long.class)
                .setParameter("username", username)
                .getSingleResult();
        return count != null && count > 0;
    }

    @Override
    public List<Trainer> findNotAssignedToTrainee(String traineeUsername) {
        // Subconsulta: los trainers que YA estan asignados a ese trainee (via la join table
        // trainees_trainers). El resultado es el complemento, restringido a trainers activos.
        return em.createQuery("""
                        select tr from Trainer tr
                        where tr.user.active = true
                          and tr not in (
                              select assigned from Trainee te join te.trainers assigned
                              where te.user.username = :traineeUsername
                          )
                        order by tr.id
                        """, Trainer.class)
                .setParameter("traineeUsername", traineeUsername)
                .getResultList();
    }

    @Override
    public long countActive() {
        return em.createQuery("select count(t) from Trainer t where t.user.active = true", Long.class)
                .getSingleResult();
    }
}
