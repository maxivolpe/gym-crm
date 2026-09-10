package com.gymcrm.service;

import com.gymcrm.dao.UserDao;
import com.gymcrm.domain.User;
import com.gymcrm.exception.AuthenticationException;
import com.gymcrm.exception.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthenticationServiceImplTest {

    @Mock
    private UserDao userDao;

    private AuthenticationServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AuthenticationServiceImpl(userDao);
    }

    @Test
    void authenticate_conCredencialesValidas_devuelveElUsuario() {
        User user = new User("Ana", "Lopez", "Ana.Lopez", "secret", true);
        when(userDao.findByUsername("Ana.Lopez")).thenReturn(Optional.of(user));

        assertSame(user, service.authenticate("Ana.Lopez", "secret"));
    }

    @Test
    void authenticate_usuarioInexistente_lanzaAuthenticationException() {
        when(userDao.findByUsername("Nadie")).thenReturn(Optional.empty());

        assertThrows(AuthenticationException.class, () -> service.authenticate("Nadie", "x"));
    }

    @Test
    void authenticate_passwordIncorrecto_lanzaAuthenticationException() {
        User user = new User("Ana", "Lopez", "Ana.Lopez", "secret", true);
        when(userDao.findByUsername("Ana.Lopez")).thenReturn(Optional.of(user));

        assertThrows(AuthenticationException.class, () -> service.authenticate("Ana.Lopez", "wrong"));
    }

    @Test
    void authenticate_sinUsername_lanzaValidationException() {
        assertThrows(ValidationException.class, () -> service.authenticate("  ", "x"));
    }

    @Test
    void changePassword_conOldPasswordValido_actualizaElUser() {
        User user = new User("Ana", "Lopez", "Ana.Lopez", "oldPw", true);
        when(userDao.findByUsername("Ana.Lopez")).thenReturn(Optional.of(user));

        service.changePassword("Ana.Lopez", "oldPw", "newPw12345");

        assertEquals("newPw12345", user.getPassword());
    }

    @Test
    void changePassword_conOldPasswordInvalido_lanzaAuthenticationExceptionYNoCambiaNada() {
        User user = new User("Ana", "Lopez", "Ana.Lopez", "oldPw", true);
        when(userDao.findByUsername("Ana.Lopez")).thenReturn(Optional.of(user));

        assertThrows(AuthenticationException.class, () ->
                service.changePassword("Ana.Lopez", "noEsLaVieja", "newPw12345"));

        assertEquals("oldPw", user.getPassword());
    }

    @Test
    void changePassword_sinNewPassword_lanzaValidationException() {
        assertThrows(ValidationException.class, () ->
                service.changePassword("Ana.Lopez", "oldPw", "   "));
    }
}
