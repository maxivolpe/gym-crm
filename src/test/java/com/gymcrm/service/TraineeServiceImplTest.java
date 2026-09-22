package com.gymcrm.service;

import com.gymcrm.dao.TraineeDao;
import com.gymcrm.dao.TrainerDao;
import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.domain.User;
import com.gymcrm.exception.AuthenticationException;
import com.gymcrm.exception.ConflictException;
import com.gymcrm.exception.EntityNotFoundException;
import com.gymcrm.exception.ValidationException;
import com.gymcrm.util.CredentialsGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TraineeServiceImplTest {

    @Mock
    private TraineeDao traineeDao;
    @Mock
    private TrainerDao trainerDao;
    @Mock
    private CredentialsGenerator credentialsGenerator;
    @Mock
    private AuthenticationService authenticationService;

    private TraineeServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new TraineeServiceImpl(traineeDao, trainerDao, credentialsGenerator, authenticationService);
    }

    private Trainee traineeWith(Long id, boolean active) {
        Trainee t = new Trainee(new User("Ana", "Lopez", "Ana.Lopez", "pw", active),
                LocalDate.of(2000, 1, 1), "Dir");
        t.setId(id);
        return t;
    }

    @Test
    void createTraineeProfile_generaCredencialesYDelegaEnElDao() {
        when(credentialsGenerator.generateUsername("Ana", "Lopez")).thenReturn("Ana.Lopez");
        when(credentialsGenerator.generatePassword()).thenReturn("gener4tedPw");
        when(traineeDao.create(any(Trainee.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Trainee result = service.createTraineeProfile("Ana", "Lopez",
                LocalDate.of(2000, 1, 1), "Calle Falsa 123");

        assertEquals("Ana.Lopez", result.getUser().getUsername());
        assertEquals("gener4tedPw", result.getUser().getPassword());
        assertTrue(result.getUser().isActive());

        ArgumentCaptor<Trainee> captor = ArgumentCaptor.forClass(Trainee.class);
        verify(traineeDao).create(captor.capture());
        assertEquals("Calle Falsa 123", captor.getValue().getAddress());
    }

    @Test
    void createTraineeProfile_sinNombre_lanzaValidationExceptionYNoGeneraCredenciales() {
        assertThrows(ValidationException.class, () ->
                service.createTraineeProfile("  ", "Lopez", LocalDate.now(), "x"));

        verify(credentialsGenerator, never()).generateUsername(anyString(), anyString());
        verify(traineeDao, never()).create(any());
    }

    @Test
    void updateTraineeProfile_siExiste_actualizaCamposPeroNoTocaCredenciales() {
        Trainee existing = new Trainee(
                new User("Ana", "Lopez", "Ana.Lopez", "originalPw", true),
                LocalDate.of(2000, 1, 1), "Direccion vieja");
        existing.setId(1L);
        when(traineeDao.findById(1L)).thenReturn(Optional.of(existing));
        when(traineeDao.update(any(Trainee.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Trainee updated = service.updateTraineeProfile("Ana.Lopez", "originalPw", 1L, "Ana", "Lopez",
                LocalDate.of(2000, 1, 1), "Direccion nueva", false);

        assertEquals("Direccion nueva", updated.getAddress());
        assertFalse(updated.getUser().isActive());
        assertEquals("originalPw", updated.getUser().getPassword());
        verify(authenticationService).authenticate("Ana.Lopez", "originalPw");
    }

    @Test
    void updateTraineeProfile_siNoExiste_lanzaExcepcionYNuncaLlamaAUpdate() {
        when(traineeDao.findById(99L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () ->
                service.updateTraineeProfile("u", "p", 99L, "Ana", "Lopez", LocalDate.now(), "x", true));

        verify(traineeDao, never()).update(any());
    }

    @Test
    void updateTraineeProfile_sinAutenticacion_abortaAntesDeTocarElDao() {
        when(authenticationService.authenticate("u", "bad"))
                .thenThrow(new AuthenticationException("Credenciales invalidas"));

        assertThrows(AuthenticationException.class, () ->
                service.updateTraineeProfile("u", "bad", 1L, "Ana", "Lopez", LocalDate.now(), "x", true));

        verify(traineeDao, never()).findById(any());
    }

    @Test
    void setTraineeActive_cambiaDeEstado() {
        when(traineeDao.findByUsername("Ana.Lopez")).thenReturn(Optional.of(traineeWith(1L, true)));

        service.setTraineeActive("Ana.Lopez", "pw", false);
        // no lanza: el estado cambio de activo a inactivo
    }

    @Test
    void setTraineeActive_alMismoEstado_lanzaConflictException_noIdempotente() {
        when(traineeDao.findByUsername("Ana.Lopez")).thenReturn(Optional.of(traineeWith(1L, true)));

        assertThrows(ConflictException.class, () ->
                service.setTraineeActive("Ana.Lopez", "pw", true));
    }

    @Test
    void deleteTraineeProfile_resuelvePorUsernameYDelegaEnElDao() {
        when(traineeDao.findByUsername("Ana.Lopez")).thenReturn(Optional.of(traineeWith(5L, true)));

        service.deleteTraineeProfile("Ana.Lopez", "pw");

        verify(authenticationService).authenticate("Ana.Lopez", "pw");
        verify(traineeDao, times(1)).delete(5L);
    }

    @Test
    void getTraineeByUsername_autenticaYDevuelveElPropioPerfil() {
        Trainee trainee = traineeWith(1L, true);
        when(traineeDao.findByUsername("Ana.Lopez")).thenReturn(Optional.of(trainee));

        assertEquals(Optional.of(trainee), service.getTraineeByUsername("Ana.Lopez", "pw"));
        verify(authenticationService).authenticate("Ana.Lopez", "pw");
    }

    @Test
    void findByUsername_autenticaAlQueLlamaYDevuelveElTraineeObjetivo() {
        Trainee trainee = traineeWith(1L, true);
        when(traineeDao.findByUsername("Ana.Lopez")).thenReturn(Optional.of(trainee));

        assertEquals(Optional.of(trainee), service.findByUsername("Carlos.Diaz", "pw", "Ana.Lopez"));
        verify(authenticationService).authenticate("Carlos.Diaz", "pw");
    }

    @Test
    void findByUsername_sinAutenticacion_abortaAntesDeConsultarElDao() {
        when(authenticationService.authenticate("x", "mala"))
                .thenThrow(new AuthenticationException("Credenciales invalidas"));

        assertThrows(AuthenticationException.class, () -> service.findByUsername("x", "mala", "Ana.Lopez"));

        verify(traineeDao, never()).findByUsername(any());
    }

    @Test
    void getAllTrainees_autenticaYDelegaEnElDao() {
        List<Trainee> all = List.of(new Trainee(), new Trainee());
        when(traineeDao.findAll()).thenReturn(all);

        assertEquals(all, service.getAllTrainees("u", "p"));
        verify(authenticationService).authenticate("u", "p");
    }

    @Test
    void updateTraineeTrainers_reemplazaLaColeccionConLosTrainersPedidos() {
        Trainee trainee = traineeWith(1L, true);
        Trainer t7 = new Trainer(new User("A", "B", "a.b", "pw", true), new TrainingType("YOGA"));
        t7.setId(7L);
        when(traineeDao.findByUsername("Ana.Lopez")).thenReturn(Optional.of(trainee));
        when(trainerDao.findById(7L)).thenReturn(Optional.of(t7));

        List<Trainer> result = service.updateTraineeTrainers("Ana.Lopez", "pw", List.of(7L));

        assertEquals(1, result.size());
        assertTrue(trainee.getTrainers().contains(t7));
    }

    @Test
    void updateTraineeTrainers_conTrainerInexistente_lanzaEntityNotFoundException() {
        when(traineeDao.findByUsername("Ana.Lopez")).thenReturn(Optional.of(traineeWith(1L, true)));
        when(trainerDao.findById(99L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () ->
                service.updateTraineeTrainers("Ana.Lopez", "pw", List.of(99L)));
    }
}
