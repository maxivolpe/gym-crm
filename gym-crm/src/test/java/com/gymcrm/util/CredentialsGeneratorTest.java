package com.gymcrm.util;

import com.gymcrm.dao.TraineeDao;
import com.gymcrm.dao.TrainerDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * Aca si usamos Mockito: a CredentialsGenerator no le interesa el detalle de como TraineeDao o
 * TrainerDao guardan datos, solo le interesa la respuesta de usernameExists(...). Mockearlos nos
 * deja simular escenarios (username libre / ya tomado por un trainee / ya tomado por un trainer)
 * sin tener que armar un DAO real cada vez.
 */
@ExtendWith(MockitoExtension.class)
class CredentialsGeneratorTest {

    @Mock
    private TraineeDao traineeDao;
    @Mock
    private TrainerDao trainerDao;

    private CredentialsGenerator generator;

    @BeforeEach
    void setUp() {
        generator = new CredentialsGenerator(traineeDao, trainerDao);
    }

    @Test
    void generateUsername_siNoHayConflicto_devuelveNombrePuntoApellido() {
        when(traineeDao.usernameExists("John.Smith")).thenReturn(false);
        when(trainerDao.usernameExists("John.Smith")).thenReturn(false);

        String username = generator.generateUsername("John", "Smith");

        assertEquals("John.Smith", username);
    }

    @Test
    void generateUsername_siYaExisteComoTrainee_agregaSufijoNumerico() {
        when(traineeDao.usernameExists("John.Smith")).thenReturn(true);
        when(traineeDao.usernameExists("John.Smith1")).thenReturn(false);
        when(trainerDao.usernameExists("John.Smith1")).thenReturn(false);

        String username = generator.generateUsername("John", "Smith");

        assertEquals("John.Smith1", username);
    }

    @Test
    void generateUsername_siYaExisteComoTrainer_tambienAgregaSufijo() {
        // Este test es el que prueba el requisito clave: el chequeo de duplicados es CRUZADO
        // entre trainee y trainer, no solo dentro de la misma entidad.
        when(traineeDao.usernameExists("John.Smith")).thenReturn(false);
        when(trainerDao.usernameExists("John.Smith")).thenReturn(true);
        when(traineeDao.usernameExists("John.Smith1")).thenReturn(false);
        when(trainerDao.usernameExists("John.Smith1")).thenReturn(false);

        String username = generator.generateUsername("John", "Smith");

        assertEquals("John.Smith1", username);
    }

    @Test
    void generateUsername_pruebaVariosSufijosHastaEncontrarUnoLibre() {
        when(traineeDao.usernameExists("John.Smith")).thenReturn(true);
        when(traineeDao.usernameExists("John.Smith1")).thenReturn(true);
        when(traineeDao.usernameExists("John.Smith2")).thenReturn(false);
        when(trainerDao.usernameExists("John.Smith2")).thenReturn(false);

        String username = generator.generateUsername("John", "Smith");

        assertEquals("John.Smith2", username);
    }

    @Test
    void generatePassword_tieneDiezCaracteresAlfanumericos() {
        String password = generator.generatePassword();

        assertEquals(10, password.length());
        assertTrue(password.chars().allMatch(Character::isLetterOrDigit));
    }

    @Test
    void generatePassword_dosLlamadasSucesivasDanResultadosDistintos() {
        assertNotEquals(generator.generatePassword(), generator.generatePassword());
    }
}
