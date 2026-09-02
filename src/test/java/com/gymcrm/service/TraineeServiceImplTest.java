package com.gymcrm.service;

import com.gymcrm.dao.TraineeDao;
import com.gymcrm.domain.Trainee;
import com.gymcrm.exception.EntityNotFoundException;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TraineeServiceImplTest {

    @Mock
    private TraineeDao traineeDao;
    @Mock
    private CredentialsGenerator credentialsGenerator;

    private TraineeServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new TraineeServiceImpl(traineeDao, credentialsGenerator);
    }

    @Test
    void createTraineeProfile_generaCredencialesYDelegaEnElDao() {
        when(credentialsGenerator.generateUsername("Ana", "Lopez")).thenReturn("Ana.Lopez");
        when(credentialsGenerator.generatePassword()).thenReturn("gener4tedPw");
        when(traineeDao.create(any(Trainee.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Trainee result = service.createTraineeProfile("Ana", "Lopez",
                LocalDate.of(2000, 1, 1), "Calle Falsa 123");

        assertEquals("Ana.Lopez", result.getUsername());
        assertEquals("gener4tedPw", result.getPassword());
        assertTrue(result.isActive());

        ArgumentCaptor<Trainee> captor = ArgumentCaptor.forClass(Trainee.class);
        verify(traineeDao).create(captor.capture());
        assertEquals("Calle Falsa 123", captor.getValue().getAddress());
    }

    @Test
    void updateTraineeProfile_siExiste_actualizaCamposPeroNoTocaCredenciales() {
        Trainee existing = new Trainee("Ana", "Lopez", "Ana.Lopez", "originalPw", true,
                LocalDate.of(2000, 1, 1), "Direccion vieja");
        existing.setUserId(1L);
        when(traineeDao.findById(1L)).thenReturn(Optional.of(existing));
        when(traineeDao.update(any(Trainee.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Trainee updated = service.updateTraineeProfile(1L, "Ana", "Lopez",
                LocalDate.of(2000, 1, 1), "Direccion nueva", false);

        assertEquals("Direccion nueva", updated.getAddress());
        assertFalse(updated.isActive());
        assertEquals("originalPw", updated.getPassword());
        assertEquals("Ana.Lopez", updated.getUsername());
    }

    @Test
    void updateTraineeProfile_siNoExiste_lanzaExcepcionYNuncaLlamaAUpdate() {
        when(traineeDao.findById(99L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () ->
                service.updateTraineeProfile(99L, "Ana", "Lopez", LocalDate.now(), "x", true));

        verify(traineeDao, never()).update(any());
    }

    @Test
    void deleteTraineeProfile_delegaEnElDao() {
        service.deleteTraineeProfile(1L);

        verify(traineeDao, times(1)).delete(1L);
    }

    @Test
    void getTraineeById_delegaEnElDao() {
        Trainee trainee = new Trainee();
        when(traineeDao.findById(1L)).thenReturn(Optional.of(trainee));

        assertEquals(Optional.of(trainee), service.getTraineeById(1L));
    }

    @Test
    void getAllTrainees_delegaEnElDao() {
        List<Trainee> all = List.of(new Trainee(), new Trainee());
        when(traineeDao.findAll()).thenReturn(all);

        assertEquals(all, service.getAllTrainees());
    }
}
