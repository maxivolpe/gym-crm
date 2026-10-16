package com.gymcrm.service;

import com.gymcrm.dao.TrainerDao;
import com.gymcrm.dao.TrainingTypeDao;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.domain.User;
import com.gymcrm.exception.ConflictException;
import com.gymcrm.exception.EntityNotFoundException;
import com.gymcrm.exception.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
    private UserFactory userFactory;

    private TrainerServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new TrainerServiceImpl(trainerDao, trainingTypeDao, userFactory);
    }

    private Trainer trainerWith(Long id, boolean active) {
        Trainer t = new Trainer(new User("Carlos", "Diaz", "Carlos.Diaz", "hash", active),
                new TrainingType("FITNESS"));
        t.setId(id);
        return t;
    }

    @Test
    void createTrainerProfile_creaElUserConElHashYDevuelveElPasswordEnClaroUnaSolaVez() {
        User newUser = new User("Carlos", "Diaz", "Carlos.Diaz", "$2a$10$hashDelPassword", true);
        when(trainingTypeDao.findByName("FITNESS")).thenReturn(Optional.of(new TrainingType("FITNESS")));
        when(userFactory.newUser("Carlos", "Diaz")).thenReturn(new Registered<>(newUser, "gener4tedPw"));
        when(trainerDao.create(any(Trainer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Registered<Trainer> result = service.createTrainerProfile("Carlos", "Diaz", "FITNESS");

        assertEquals("Carlos.Diaz", result.profile().getUser().getUsername());
        assertEquals("FITNESS", result.profile().getSpecialization().getName());
        assertEquals("$2a$10$hashDelPassword", result.profile().getUser().getPassword());
        assertEquals("gener4tedPw", result.rawPassword());
    }

    @Test
    void createTrainerProfile_sinEspecialidad_lanzaValidationException() {
        assertThrows(ValidationException.class, () ->
                service.createTrainerProfile("Carlos", "Diaz", null));

        verify(trainerDao, never()).create(any());
    }

    @Test
    void createTrainerProfile_conEspecialidadDesconocida_lanzaEntityNotFoundYNoCreaCredenciales() {
        when(trainingTypeDao.findByName("NOPE")).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> service.createTrainerProfile("Carlos", "Diaz", "NOPE"));

        verify(userFactory, never()).newUser(any(), any());
        verify(trainerDao, never()).create(any());
    }

    @Test
    void updateTrainerProfile_siExiste_actualizaCamposPeroNoTocaCredenciales() {
        Trainer existing = new Trainer(
                new User("Carlos", "Diaz", "Carlos.Diaz", "hashOriginal", true),
                new TrainingType("FITNESS"));
        existing.setId(1L);
        when(trainerDao.findById(1L)).thenReturn(Optional.of(existing));
        when(trainingTypeDao.findByName("YOGA")).thenReturn(Optional.of(new TrainingType("YOGA")));
        when(trainerDao.update(any(Trainer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Trainer updated = service.updateTrainerProfile(1L, "Carlos", "Diaz", "YOGA", false);

        assertEquals("YOGA", updated.getSpecialization().getName());
        assertEquals("hashOriginal", updated.getUser().getPassword());
    }

    @Test
    void updateTrainerProfile_siNoExiste_lanzaExcepcionYNuncaLlamaAUpdate() {
        when(trainerDao.findById(99L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () ->
                service.updateTrainerProfile(99L, "Carlos", "Diaz", "YOGA", true));

        verify(trainerDao, never()).update(any());
    }

    @Test
    void updateTrainerProfile_sinCamposObligatorios_lanzaValidationException() {
        assertThrows(ValidationException.class, () -> service.updateTrainerProfile(null, "Carlos", "Diaz", "YOGA", true));
        assertThrows(ValidationException.class, () -> service.updateTrainerProfile(1L, "", "Diaz", "YOGA", true));

        verify(trainerDao, never()).findById(any());
    }

    @Test
    void setTrainerActive_alMismoEstado_lanzaConflictException_noIdempotente() {
        when(trainerDao.findByUsername("Carlos.Diaz")).thenReturn(Optional.of(trainerWith(1L, false)));

        assertThrows(ConflictException.class, () -> service.setTrainerActive("Carlos.Diaz", false));
    }

    @Test
    void setTrainerActive_cambiaDeEstado() {
        Trainer trainer = trainerWith(1L, false);
        when(trainerDao.findByUsername("Carlos.Diaz")).thenReturn(Optional.of(trainer));

        service.setTrainerActive("Carlos.Diaz", true);

        assertTrue(trainer.getUser().isActive());
    }

    @Test
    void setTrainerActive_siNoExiste_lanzaEntityNotFound() {
        when(trainerDao.findByUsername("Nadie")).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> service.setTrainerActive("Nadie", true));
    }

    @Test
    void getTrainerByUsername_devuelveElPerfil() {
        Trainer trainer = trainerWith(1L, true);
        when(trainerDao.findByUsername("Carlos.Diaz")).thenReturn(Optional.of(trainer));

        assertEquals(Optional.of(trainer), service.getTrainerByUsername("Carlos.Diaz"));
    }

    @Test
    void getAllTrainers_delegaEnElDao() {
        List<Trainer> all = List.of(new Trainer(), new Trainer());
        when(trainerDao.findAll()).thenReturn(all);

        assertEquals(all, service.getAllTrainers());
    }

    @Test
    void getUnassignedTrainers_delegaEnElDao() {
        List<Trainer> unassigned = List.of(trainerWith(1L, true));
        when(trainerDao.findNotAssignedToTrainee("Ana.Lopez")).thenReturn(unassigned);

        assertEquals(unassigned, service.getUnassignedTrainers("Ana.Lopez"));
    }
}
