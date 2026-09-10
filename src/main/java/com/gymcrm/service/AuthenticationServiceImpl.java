package com.gymcrm.service;

import com.gymcrm.dao.UserDao;
import com.gymcrm.domain.User;
import com.gymcrm.exception.AuthenticationException;
import com.gymcrm.util.Validations;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AuthenticationServiceImpl implements AuthenticationService {

    private static final Logger log = LoggerFactory.getLogger(AuthenticationServiceImpl.class);

    private final UserDao userDao;

    public AuthenticationServiceImpl(UserDao userDao) {
        this.userDao = userDao;
    }

    @Override
    public User authenticate(String username, String password) {
        Validations.requireText(username, "username");
        Validations.requireText(password, "password");

        User user = userDao.findByUsername(username)
                .orElseThrow(() -> rejected(username));
        if (!user.getPassword().equals(password)) {
            throw rejected(username);
        }
        log.debug("Autenticacion OK para username={}", username);
        return user;
    }

    @Override
    @Transactional
    public void changePassword(String username, String oldPassword, String newPassword) {
        Validations.requireText(newPassword, "newPassword");
        // authenticate(...) valida el password actual y devuelve el User; al correr dentro de esta
        // transaccion read-write, la entidad queda GESTIONADA y el cambio se persiste por
        // dirty-checking al hacer commit (no hace falta un metodo update en el DAO).
        User user = authenticate(username, oldPassword);
        user.setPassword(newPassword);
        log.info("Password cambiada para username={}", username);
    }

    private AuthenticationException rejected(String username) {
        // Se loguea el username (no el password) para poder auditar intentos fallidos; el mensaje
        // de la excepcion es generico para no filtrar que usernames existen.
        log.warn("Autenticacion rechazada para username={}", username);
        return new AuthenticationException("Credenciales invalidas");
    }
}
