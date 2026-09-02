package com.gymcrm.service;

import com.gymcrm.dao.TraineeDao;
import com.gymcrm.dao.TrainerDao;
import com.gymcrm.dao.TrainingDao;
import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.Training;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.exception.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TrainingServiceImplTest {

    @Mock
    private TrainingDao trainingDao;
    @Mock
    private TraineeDao traineeDao;
    @Mock
    private TrainerDao trainerDao;

    private TrainingServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new TrainingServiceImpl(trainingDao, traineeDao, trainerDao);
    }

    @Test
    void createTraining_siTraineeYTrainerExisten_creaElTraining() {
        when(traineeDao.findById(1L)).thenReturn(Optional.of(new Trainee()));
        when(trainerDao.findById(2L)).thenReturn(Optional.of(new Trainer()));
        when(trainingDao.create(any(Training.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Training result = service.createTraining(1L, 2L, "Sesion", TrainingType.CARDIO,
                LocalDate.of(2026, 9, 1), 30);

        assertEquals(1L, result.getTraineeId());
        assertEquals(2L, result.getTrainerId());
        assertEquals("Sesion", result.getTrainingName());
    }

    @Test
    void createTraining_siElTraineeNoExiste_lanzaExcepcionYNuncaCreaElTraining() {
        when(traineeDao.findById(1L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () ->
                service.createTraining(1L, 2L, "Sesion", TrainingType.CARDIO, LocalDate.now(), 30));

        verify(trainingDao, never()).create(any());
    }

    @Test
    void createTraining_siElTrainerNoExiste_lanzaExcepcionYNuncaCreaElTraining() {
        when(traineeDao.findById(1L)).thenReturn(Optional.of(new Trainee()));
        when(trainerDao.findById(2L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () ->
                service.createTraining(1L, 2L, "Sesion", TrainingType.CARDIO, LocalDate.now(), 30));

        verify(trainingDao, never()).create(any());
    }

    @Test
    void getAllTrainings_delegaEnElDao() {
        List<Training> all = List.of(new Training());
        when(trainingDao.findAll()).thenReturn(all);

        assertEquals(all, service.getAllTrainings());
    }
}
