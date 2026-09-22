package com.gymcrm.service;

import com.gymcrm.dao.TrainerDao;
import com.gymcrm.dao.TrainingTypeDao;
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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TrainerServiceImplTest {

    @Mock
    private TrainerDao trainerDao;
    @Mock
    private TrainingTypeDao trainingTypeDao;
    @Mock
    private CredentialsGenerator credentialsGenerator;
    @Mock
    private AuthenticationService authenticationService;

    private TrainerServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new TrainerServiceImpl(trainerDao, trainingTypeDao, credentialsGenerator, authenticationService);
    }

    private Trainer trainerWith(Long id, boolean active) {
        Trainer t = new Trainer(new User("Carlos", "Diaz", "Carlos.Diaz", "pw", active),
                new TrainingType("FITNESS"));
        t.setId(id);
        return t;
    }

    @Test
    void createTrainerProfile_generaCredencialesYDelegaEnElDao() {
        when(trainingTypeDao.findByName("FITNESS")).thenReturn(Optional.of(new TrainingType("FITNESS")));
        when(credentialsGenerator.generateUsername("Carlos", "Diaz")).thenReturn("Carlos.Diaz");
        when(credentialsGenerator.generatePassword()).thenReturn("gener4tedPw");
        when(trainerDao.create(any(Trainer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Trainer result = service.createTrainerProfile("Carlos", "Diaz", "FITNESS");

        assertEquals("Carlos.Diaz", result.getUser().getUsername());
        assertEquals("FITNESS", result.getSpecialization().getName());
    }

    @Test
    void createTrainerProfile_sinEspecialidad_lanzaValidationException() {
        assertThrows(ValidationException.class, () ->
                service.createTrainerProfile("Carlos", "Diaz", null));

        verify(trainerDao, never()).create(any());
    }

    @Test
    void updateTrainerProfile_siExiste_actualizaCamposPeroNoTocaCredenciales() {
        Trainer existing = new Trainer(
                new User("Carlos", "Diaz", "Carlos.Diaz", "originalPw", true),
                new TrainingType("FITNESS"));
        existing.setId(1L);
        when(trainerDao.findById(1L)).thenReturn(Optional.of(existing));
        when(trainingTypeDao.findByName("YOGA")).thenReturn(Optional.of(new TrainingType("YOGA")));
        when(trainerDao.update(any(Trainer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Trainer updated = service.updateTrainerProfile("Carlos.Diaz", "originalPw", 1L,
                "Carlos", "Diaz", "YOGA", false);

        assertEquals("YOGA", updated.getSpecialization().getName());
        assertEquals("originalPw", updated.getUser().getPassword());
        verify(authenticationService).authenticate("Carlos.Diaz", "originalPw");
    }

    @Test
    void updateTrainerProfile_siNoExiste_lanzaExcepcionYNuncaLlamaAUpdate() {
        when(trainerDao.findById(99L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () ->
                service.updateTrainerProfile("u", "p", 99L, "Carlos", "Diaz", "YOGA", true));

        verify(trainerDao, never()).update(any());
    }

    @Test
    void updateTrainerProfile_sinAutenticacion_abortaAntesDeTocarElDao() {
        when(authenticationService.authenticate("u", "bad"))
                .thenThrow(new AuthenticationException("Credenciales invalidas"));

        assertThrows(AuthenticationException.class, () ->
                service.updateTrainerProfile("u", "bad", 1L, "Carlos", "Diaz", "YOGA", true));

        verify(trainerDao, never()).findById(any());
    }

    @Test
    void setTrainerActive_alMismoEstado_lanzaConflictException_noIdempotente() {
        when(trainerDao.findByUsername("Carlos.Diaz")).thenReturn(Optional.of(trainerWith(1L, false)));

        assertThrows(ConflictException.class, () ->
                service.setTrainerActive("Carlos.Diaz", "pw", false));
    }

    @Test
    void setTrainerActive_cambiaDeEstado() {
        when(trainerDao.findByUsername("Carlos.Diaz")).thenReturn(Optional.of(trainerWith(1L, false)));

        service.setTrainerActive("Carlos.Diaz", "pw", true);
    }

    @Test
    void getTrainerByUsername_autenticaYDevuelveElPropioPerfil() {
        Trainer trainer = trainerWith(1L, true);
        when(trainerDao.findByUsername("Carlos.Diaz")).thenReturn(Optional.of(trainer));

        assertEquals(Optional.of(trainer), service.getTrainerByUsername("Carlos.Diaz", "pw"));
        verify(authenticationService).authenticate("Carlos.Diaz", "pw");
    }

    @Test
    void findByUsername_autenticaAlQueLlamaYDevuelveElTrainerObjetivo() {
        Trainer trainer = trainerWith(1L, true);
        when(trainerDao.findByUsername("Carlos.Diaz")).thenReturn(Optional.of(trainer));

        assertEquals(Optional.of(trainer), service.findByUsername("Ana.Lopez", "pw", "Carlos.Diaz"));
        verify(authenticationService).authenticate("Ana.Lopez", "pw");
    }

    @Test
    void findByUsername_sinAutenticacion_abortaAntesDeConsultarElDao() {
        when(authenticationService.authenticate("x", "mala"))
                .thenThrow(new AuthenticationException("Credenciales invalidas"));

        assertThrows(AuthenticationException.class, () -> service.findByUsername("x", "mala", "Carlos.Diaz"));

        verify(trainerDao, never()).findByUsername(any());
    }

    @Test
    void getAllTrainers_autenticaYDelegaEnElDao() {
        List<Trainer> all = List.of(new Trainer(), new Trainer());
        when(trainerDao.findAll()).thenReturn(all);

        assertEquals(all, service.getAllTrainers("u", "p"));
        verify(authenticationService).authenticate("u", "p");
    }

    @Test
    void getUnassignedTrainers_autenticaYDelegaEnElDao() {
        List<Trainer> unassigned = List.of(trainerWith(1L, true));
        when(trainerDao.findNotAssignedToTrainee("Ana.Lopez")).thenReturn(unassigned);

        assertEquals(unassigned, service.getUnassignedTrainers("Ana.Lopez", "pw"));
        verify(authenticationService).authenticate("Ana.Lopez", "pw");
    }
}
