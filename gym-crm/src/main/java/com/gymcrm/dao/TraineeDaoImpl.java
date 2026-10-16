package com.gymcrm.dao;

import com.gymcrm.domain.Trainee;
import com.gymcrm.exception.EntityNotFoundException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Implementacion de {@link TraineeDao} sobre Hibernate/JPA. Reemplaza a la version en memoria
 * (un {@code Map}) del modulo anterior.
 *
 * <p>Usa el {@link EntityManager} que inyecta el contenedor via {@code @PersistenceContext}: es
 * el EM "de la transaccion en curso", gestionado por Spring. El DAO no abre ni cierra
 * transacciones — de eso se ocupa la capa de servicio ({@code @Transactional}).</p>
 */
@Repository
public class TraineeDaoImpl implements TraineeDao {

    private static final Logger log = LoggerFactory.getLogger(TraineeDaoImpl.class);

    @PersistenceContext
    private EntityManager em;

    @Override
    public Trainee create(Trainee trainee) {
        em.persist(trainee);
        log.info("Trainee creado: id={}, username={}", trainee.getId(), trainee.getUser().getUsername());
        return trainee;
    }

    @Override
    public Trainee update(Trainee trainee) {
        Long id = trainee.getId();
        if (id == null || em.find(Trainee.class, id) == null) {
            log.warn("Intento de actualizar un Trainee inexistente: id={}", id);
            throw new EntityNotFoundException("No existe Trainee con id " + id);
        }
        Trainee merged = em.merge(trainee);
        log.info("Trainee actualizado: id={}", merged.getId());
        return merged;
    }

    @Override
    public void delete(Long id) {
        Trainee trainee = em.find(Trainee.class, id);
        if (trainee == null) {
            log.warn("Intento de borrar un Trainee inexistente: id={}", id);
            throw new EntityNotFoundException("No existe Trainee con id " + id);
        }
        // El cascade REMOVE de Trainee.trainings borra sus trainings; el cascade ALL de
        // Trainee.user borra la fila de users (Nota 7: hard delete + cascada).
        em.remove(trainee);
        // flush: los DELETE se ejecutan ahora y no recien al commit. Asi, si la base los rechaza, falla aca,
        // ANTES de que el servicio avise al microservicio de workload (ver TraineeServiceImpl).
        em.flush();
        log.info("Trainee eliminado: id={} (trainings y user en cascada)", id);
    }

    @Override
    public Optional<Trainee> findById(Long id) {
        return Optional.ofNullable(em.find(Trainee.class, id));
    }

    @Override
    public Optional<Trainee> findByUsername(String username) {
        return em.createQuery(
                        "select t from Trainee t where t.user.username = :username", Trainee.class)
                .setParameter("username", username)
                .getResultStream()
                .findFirst();
    }

    @Override
    public List<Trainee> findAll() {
        return em.createQuery("select t from Trainee t", Trainee.class).getResultList();
    }

    @Override
    public boolean usernameExists(String username) {
        Long count = em.createQuery(
                        "select count(t) from Trainee t where t.user.username = :username", Long.class)
                .setParameter("username", username)
                .getSingleResult();
        return count != null && count > 0;
    }

    @Override
    public long countActive() {
        return em.createQuery("select count(t) from Trainee t where t.user.active = true", Long.class)
                .getSingleResult();
    }
}
