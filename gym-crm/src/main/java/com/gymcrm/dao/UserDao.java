package com.gymcrm.dao;

import com.gymcrm.domain.User;

import java.util.Optional;

/**
 * Acceso a la tabla {@code users} por username. Existe para la autenticacion: el username es un
 * namespace compartido entre trainees y trainers (ya lo era en el modulo anterior, ver
 * {@code CredentialsGenerator}), asi que autenticar es una unica consulta sobre {@code users},
 * sin importar si detras hay un trainee o un trainer.
 */
public interface UserDao {

    Optional<User> findByUsername(String username);
}
