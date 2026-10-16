package com.gymcrm.security;

import com.gymcrm.dao.UserDao;
import com.gymcrm.domain.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GymUserDetailsServiceTest {

    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUVWXYZ0123456";

    @Mock
    private UserDao userDao;

    @InjectMocks
    private GymUserDetailsService service;

    @Test
    void loadUserByUsername_existente_devuelveElHashGuardado_nuncaElPasswordEnClaro() {
        when(userDao.findByUsername("Ana.Lopez")).thenReturn(Optional.of(new User("Ana", "Lopez", "Ana.Lopez", HASH, true)));

        UserDetails details = service.loadUserByUsername("Ana.Lopez");

        assertEquals("Ana.Lopez", details.getUsername());
        assertEquals(HASH, details.getPassword());
        assertTrue(details.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_USER")));
    }

    @Test
    void loadUserByUsername_cuentaDesactivada_igualPuedeAutenticarse() {
        // is_active es un estado del perfil que el propio usuario cambia por la API (self-service): si
        // desactivarla impidiera el login, nadie podria volver a activarla.
        when(userDao.findByUsername("Ana.Lopez")).thenReturn(Optional.of(new User("Ana", "Lopez", "Ana.Lopez", HASH, false)));

        UserDetails details = service.loadUserByUsername("Ana.Lopez");

        assertTrue(details.isEnabled());
        assertTrue(details.isAccountNonLocked());
    }

    @Test
    void loadUserByUsername_inexistente_lanzaUsernameNotFound_sinRepetirElUsername() {
        when(userDao.findByUsername("Nadie")).thenReturn(Optional.empty());

        UsernameNotFoundException error = assertThrows(UsernameNotFoundException.class,
                () -> service.loadUserByUsername("Nadie"));

        assertFalse(error.getMessage().contains("Nadie"));
    }
}
