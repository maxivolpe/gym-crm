package com.gymcrm.service;

import com.gymcrm.dao.TrainerDao;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.exception.EntityNotFoundException;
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
    private CredentialsGenerator credentialsGenerator;

    private TrainerServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new TrainerServiceImpl(trainerDao, credentialsGenerator);
    }

    @Test
    void createTrainerProfile_generaCredencialesYDelegaEnElDao() {
        when(credentialsGenerator.generateUsername("Carlos", "Diaz")).thenReturn("Carlos.Diaz");
        when(credentialsGenerator.generatePassword()).thenReturn("gener4tedPw");
        when(trainerDao.create(any(Trainer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Trainer result = service.createTrainerProfile("Carlos", "Diaz", TrainingType.FITNESS);

        assertEquals("Carlos.Diaz", result.getUsername());
        assertEquals(TrainingType.FITNESS, result.getSpecialization());
    }

    @Test
    void updateTrainerProfile_siExiste_actualizaCamposPeroNoTocaCredenciales() {
        Trainer existing = new Trainer("Carlos", "Diaz", "Carlos.Diaz", "originalPw", true, TrainingType.FITNESS);
        existing.setUserId(1L);
        when(trainerDao.findById(1L)).thenReturn(Optional.of(existing));
        when(trainerDao.update(any(Trainer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Trainer updated = service.updateTrainerProfile(1L, "Carlos", "Diaz", TrainingType.YOGA, false);

        assertEquals(TrainingType.YOGA, updated.getSpecialization());
        assertEquals("originalPw", updated.getPassword());
    }

    @Test
    void updateTrainerProfile_siNoExiste_lanzaExcepcionYNuncaLlamaAUpdate() {
        when(trainerDao.findById(99L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () ->
                service.updateTrainerProfile(99L, "Carlos", "Diaz", TrainingType.YOGA, true));

        verify(trainerDao, never()).update(any());
    }

    @Test
    void getAllTrainers_delegaEnElDao() {
        List<Trainer> all = List.of(new Trainer(), new Trainer());
        when(trainerDao.findAll()).thenReturn(all);

        assertEquals(all, service.getAllTrainers());
    }
}
