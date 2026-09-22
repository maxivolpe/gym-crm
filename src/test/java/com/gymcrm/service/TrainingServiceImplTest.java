package com.gymcrm.service;

import com.gymcrm.dao.TraineeDao;
import com.gymcrm.dao.TrainerDao;
import com.gymcrm.dao.TrainingDao;
import com.gymcrm.dao.TrainingTypeDao;
import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.Training;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.domain.User;
import com.gymcrm.exception.AccessDeniedException;
import com.gymcrm.exception.AuthenticationException;
import com.gymcrm.exception.EntityNotFoundException;
import com.gymcrm.exception.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
    @Mock
    private TrainingTypeDao trainingTypeDao;
    @Mock
    private AuthenticationService authenticationService;

    private TrainingServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new TrainingServiceImpl(trainingDao, traineeDao, trainerDao, trainingTypeDao,
                authenticationService);
    }

    private Trainee traineeNamed(String username) {
        return new Trainee(new User("Ana", "Lopez", username, "pw", true), LocalDate.of(2000, 1, 1), "x");
    }

    private Trainer trainerNamed(String username) {
        return new Trainer(new User("Carlos", "Diaz", username, "pw", true), new TrainingType("CARDIO"));
    }

    @Test
    void createTraining_siQuienAgendaEsElTrainee_creaElTrainingYAsociaElTrainer() {
        Trainee trainee = traineeNamed("Ana.Lopez");
        Trainer trainer = trainerNamed("Carlos.Diaz");
        when(traineeDao.findById(1L)).thenReturn(Optional.of(trainee));
        when(trainerDao.findById(2L)).thenReturn(Optional.of(trainer));
        when(trainingTypeDao.findByName("CARDIO")).thenReturn(Optional.of(new TrainingType("CARDIO")));
        when(trainingDao.create(any(Training.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Training result = service.createTraining("Ana.Lopez", "p", 1L, 2L, "Sesion", "CARDIO",
                LocalDate.of(2026, 9, 1), 30);

        assertSame(trainee, result.getTrainee());
        assertSame(trainer, result.getTrainer());
        assertEquals("CARDIO", result.getTrainingType().getName());
        assertTrue(trainee.getTrainers().contains(trainer), "el trainer queda asociado al trainee");
        verify(authenticationService).authenticate("Ana.Lopez", "p");
    }

    @Test
    void createTraining_siQuienAgendaEsElTrainer_tambienPuede() {
        Trainee trainee = traineeNamed("Ana.Lopez");
        Trainer trainer = trainerNamed("Carlos.Diaz");
        when(traineeDao.findById(1L)).thenReturn(Optional.of(trainee));
        when(trainerDao.findById(2L)).thenReturn(Optional.of(trainer));
        when(trainingTypeDao.findByName("CARDIO")).thenReturn(Optional.of(new TrainingType("CARDIO")));
        when(trainingDao.create(any(Training.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Training result = service.createTraining("Carlos.Diaz", "p", 1L, 2L, "Sesion", "CARDIO",
                LocalDate.of(2026, 9, 1), 30);

        assertSame(trainer, result.getTrainer());
        verify(trainingDao).create(any(Training.class));
    }

    @Test
    void createTraining_siQuienAgendaNoEsNiElTraineeNiElTrainer_lanzaAccessDeniedYNuncaCreaElTraining() {
        when(traineeDao.findById(1L)).thenReturn(Optional.of(traineeNamed("Ana.Lopez")));
        when(trainerDao.findById(2L)).thenReturn(Optional.of(trainerNamed("Carlos.Diaz")));

        assertThrows(AccessDeniedException.class, () ->
                service.createTraining("Intruso", "p", 1L, 2L, "Sesion", "CARDIO", LocalDate.now(), 30));

        verify(authenticationService).authenticate("Intruso", "p");
        verify(trainingDao, never()).create(any());
        verify(trainingTypeDao, never()).findByName(any());
    }

    @Test
    void createTraining_conDuracionNoPositiva_lanzaValidationException() {
        assertThrows(ValidationException.class, () ->
                service.createTraining("u", "p", 1L, 2L, "Sesion", "CARDIO", LocalDate.now(), 0));

        verify(trainingDao, never()).create(any());
    }

    @Test
    void createTraining_sinAutenticacion_abortaAntesDeTocarElDao() {
        when(authenticationService.authenticate("u", "bad"))
                .thenThrow(new AuthenticationException("Credenciales invalidas"));

        assertThrows(AuthenticationException.class, () ->
                service.createTraining("u", "bad", 1L, 2L, "Sesion", "CARDIO", LocalDate.now(), 30));

        verify(traineeDao, never()).findById(any());
    }

    @Test
    void createTraining_siElTraineeNoExiste_lanzaExcepcionYNuncaCreaElTraining() {
        when(traineeDao.findById(1L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () ->
                service.createTraining("u", "p", 1L, 2L, "Sesion", "CARDIO", LocalDate.now(), 30));

        verify(trainingDao, never()).create(any());
    }

    @Test
    void createTraining_siElTipoNoExiste_lanzaExcepcionYNuncaCreaElTraining() {
        when(traineeDao.findById(1L)).thenReturn(Optional.of(traineeNamed("Ana.Lopez")));
        when(trainerDao.findById(2L)).thenReturn(Optional.of(trainerNamed("Carlos.Diaz")));
        when(trainingTypeDao.findByName("NOPE")).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () ->
                service.createTraining("Ana.Lopez", "p", 1L, 2L, "Sesion", "NOPE", LocalDate.now(), 30));

        verify(trainingDao, never()).create(any());
    }

    @Test
    void getAllTrainings_autenticaYDelegaEnElDao() {
        List<Training> all = List.of(new Training());
        when(trainingDao.findAll()).thenReturn(all);

        assertEquals(all, service.getAllTrainings("u", "p"));
        verify(authenticationService).authenticate("u", "p");
    }

    @Test
    void getTraineeTrainings_autenticaYPasaLosCriteriosAlDao() {
        List<Training> expected = List.of(new Training());
        LocalDate from = LocalDate.of(2026, 1, 1);
        LocalDate to = LocalDate.of(2026, 12, 31);
        when(trainingDao.findByTraineeCriteria("Ana.Lopez", from, to, "Carlos", "CARDIO"))
                .thenReturn(expected);

        assertEquals(expected, service.getTraineeTrainings("Ana.Lopez", "pw", from, to, "Carlos", "CARDIO"));
        verify(authenticationService).authenticate("Ana.Lopez", "pw");
    }

    @Test
    void getTrainerTrainings_autenticaYPasaLosCriteriosAlDao() {
        List<Training> expected = List.of(new Training());
        when(trainingDao.findByTrainerCriteria("Carlos.Diaz", null, null, null))
                .thenReturn(expected);

        assertEquals(expected,
                service.getTrainerTrainings("Carlos.Diaz", "pw", null, null, null));
        verify(authenticationService).authenticate("Carlos.Diaz", "pw");
    }
}
