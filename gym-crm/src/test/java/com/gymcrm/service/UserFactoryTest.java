package com.gymcrm.service;

import com.gymcrm.domain.User;
import com.gymcrm.util.CredentialsGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserFactoryTest {

    @Mock
    private CredentialsGenerator credentialsGenerator;

    // Costo minimo de BCrypt: el test verifica el comportamiento, no la dureza del hash, y asi corre rapido.
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

    private UserFactory factory;

    @BeforeEach
    void setUp() {
        factory = new UserFactory(credentialsGenerator, passwordEncoder);
    }

    @Test
    void newUser_usaElUsernameYElPasswordQueGeneraElGenerator_sinCambiarSusReglas() {
        when(credentialsGenerator.generateUsername("Ana", "Lopez")).thenReturn("Ana.Lopez");
        when(credentialsGenerator.generatePassword()).thenReturn("aB3dE9fG1h");

        Registered<User> registered = factory.newUser("Ana", "Lopez");

        assertEquals("Ana.Lopez", registered.profile().getUsername());
        assertEquals("Ana", registered.profile().getFirstName());
        assertEquals("Lopez", registered.profile().getLastName());
        assertTrue(registered.profile().isActive());
        assertEquals("aB3dE9fG1h", registered.rawPassword());
    }

    @Test
    void newUser_guardaElPasswordHasheado_nuncaEnClaro() {
        when(credentialsGenerator.generateUsername("Ana", "Lopez")).thenReturn("Ana.Lopez");
        when(credentialsGenerator.generatePassword()).thenReturn("aB3dE9fG1h");

        User user = factory.newUser("Ana", "Lopez").profile();

        assertNotEquals("aB3dE9fG1h", user.getPassword());
        assertTrue(user.getPassword().startsWith("$2"), "formato BCrypt");
        assertTrue(passwordEncoder.matches("aB3dE9fG1h", user.getPassword()));
        assertFalse(user.getPassword().contains("aB3dE9fG1h"));
    }

    @Test
    void newUser_dosUsuariosConElMismoPassword_terminanConHashesDistintos_porLaSal() {
        when(credentialsGenerator.generateUsername("Ana", "Lopez")).thenReturn("Ana.Lopez");
        when(credentialsGenerator.generateUsername("Carlos", "Diaz")).thenReturn("Carlos.Diaz");
        when(credentialsGenerator.generatePassword()).thenReturn("mismoPassword");

        String hashAna = factory.newUser("Ana", "Lopez").profile().getPassword();
        String hashCarlos = factory.newUser("Carlos", "Diaz").profile().getPassword();

        assertNotEquals(hashAna, hashCarlos);
    }

    @Test
    void registered_toString_nuncaIncluyeElPasswordEnClaro() {
        Registered<String> registered = new Registered<>("perfil", "secreto-en-claro");

        assertFalse(registered.toString().contains("secreto-en-claro"));
        assertTrue(registered.toString().contains("perfil"));
    }
}
