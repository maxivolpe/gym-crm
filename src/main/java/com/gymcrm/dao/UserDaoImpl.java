package com.gymcrm.dao;

import com.gymcrm.domain.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class UserDaoImpl implements UserDao {

    @PersistenceContext
    private EntityManager em;

    @Override
    public Optional<User> findByUsername(String username) {
        // getResultList() y no getResultStream(): el stream es lazy y mantiene abierto el ResultSet, que
        // se cierra apenas termina la llamada si no hay una transaccion en curso. Quien autentica
        // (GymUserDetailsService, de Spring Security) no tiene por que estar dentro de una.
        return em.createQuery("select u from User u where u.username = :username", User.class)
                .setParameter("username", username)
                .getResultList()
                .stream()
                .findFirst();
    }
}
