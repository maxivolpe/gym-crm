package com.gymcrm.security;

import com.gymcrm.dao.UserDao;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/**
 * Le dice a Spring Security como encontrar a un usuario por su username: es el origen de datos del
 * {@code DaoAuthenticationProvider} que valida el login. Devuelve el HASH BCrypt guardado en la
 * tabla {@code users}; la comparacion con el password que escribio el usuario la hace el
 * {@code PasswordEncoder}, nunca esta clase.
 *
 * <p>Una cuenta desactivada (campo {@code is_active}) SI puede autenticarse. Es a proposito: el modelo
 * es self-service, asi que el unico que puede volver a activarla es ella misma; impedirle el login la
 * dejaria bloqueada para siempre. {@code is_active} es un estado del perfil que se consulta y se
 * cambia por la API, no un permiso de acceso.</p>
 */
@Service
public class GymUserDetailsService implements UserDetailsService {

    private final UserDao userDao;

    public GymUserDetailsService(UserDao userDao) {
        this.userDao = userDao;
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        com.gymcrm.domain.User user = userDao.findByUsername(username)
                // Sin el username en el mensaje: DaoAuthenticationProvider lo convierte en un
                // BadCredentialsException generico, y esto no debe terminar en ninguna respuesta.
                .orElseThrow(() -> new UsernameNotFoundException("Usuario inexistente"));
        return org.springframework.security.core.userdetails.User.withUsername(user.getUsername())
                .password(user.getPassword())
                .roles("USER")
                .build();
    }
}
