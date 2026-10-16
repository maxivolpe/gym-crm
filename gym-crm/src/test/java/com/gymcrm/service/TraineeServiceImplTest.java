package com.gymcrm.service;

import com.gymcrm.dao.TraineeDao;
import com.gymcrm.dao.TrainerDao;
import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.Training;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.domain.User;
import com.gymcrm.exception.ConflictException;
import com.gymcrm.exception.EntityNotFoundException;
import com.gymcrm.exception.ValidationException;
import com.gymcrm.integration.workload.TrainerWorkloadNotifier;
import com.gymcrm.integration.workload.WorkloadAction;
import com.gymcrm.integration.workload.WorkloadNotice;
import com.gymcrm.integration.workload.WorkloadUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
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
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TraineeServiceImplTest {

    @Mock
    private TraineeDao traineeDao;
    @Mock
    private TrainerDao trainerDao;
    @Mock
    private UserFactory userFactory;
    @Mock
    private TrainerWorkloadNotifier workloadNotifier;

    private TraineeServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new TraineeServiceImpl(traineeDao, trainerDao, userFactory, workloadNotifier);
    }

    private Trainee traineeWith(Long id, boolean active) {
        Trainee t = new Trainee(new User("Ana", "Lopez", "Ana.Lopez", "hash", active),
                LocalDate.of(2000, 1, 1), "Dir");
        t.setId(id);
        return t;
    }

    @Test
    void createTraineeProfile_creaElUserConElHashYDevuelveElPasswordEnClaroUnaSolaVez() {
        User newUser = new User("Ana", "Lopez", "Ana.Lopez", "$2a$10$hashDelPassword", true);
        when(userFactory.newUser("Ana", "Lopez")).thenReturn(new Registered<>(newUser, "gener4tedPw"));
        when(traineeDao.create(any(Trainee.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Registered<Trainee> result = service.createTraineeProfile("Ana", "Lopez",
                LocalDate.of(2000, 1, 1), "Calle Falsa 123");

        assertEquals("Ana.Lopez", result.profile().getUser().getUsername());
        assertEquals("$2a$10$hashDelPassword", result.profile().getUser().getPassword(), "la entidad guarda el hash");
        assertEquals("gener4tedPw", result.rawPassword(), "el password en claro solo viaja en el resultado");
        assertTrue(result.profile().getUser().isActive());

        ArgumentCaptor<Trainee> captor = ArgumentCaptor.forClass(Trainee.class);
        verify(traineeDao).create(captor.capture());
        assertEquals("Calle Falsa 123", captor.getValue().getAddress());
    }

    @Test
    void createTraineeProfile_sinNombre_lanzaValidationExceptionYNoGeneraCredenciales() {
        assertThrows(ValidationException.class, () ->
                service.createTraineeProfile("  ", "Lopez", LocalDate.now(), "x"));

        verify(userFactory, never()).newUser(anyString(), anyString());
        verify(traineeDao, never()).create(any());
    }

    @Test
    void updateTraineeProfile_siExiste_actualizaCamposPeroNoTocaCredenciales() {
        Trainee existing = new Trainee(
                new User("Ana", "Lopez", "Ana.Lopez", "hashOriginal", true),
                LocalDate.of(2000, 1, 1), "Direccion vieja");
        existing.setId(1L);
        when(traineeDao.findById(1L)).thenReturn(Optional.of(existing));
        when(traineeDao.update(any(Trainee.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Trainee updated = service.updateTraineeProfile(1L, "Ana", "Lopez",
                LocalDate.of(2000, 1, 1), "Direccion nueva", false);

        assertEquals("Direccion nueva", updated.getAddress());
        assertFalse(updated.getUser().isActive());
        assertEquals("hashOriginal", updated.getUser().getPassword());
        assertEquals("Ana.Lopez", updated.getUser().getUsername());
    }

    @Test
    void updateTraineeProfile_siNoExiste_lanzaExcepcionYNuncaLlamaAUpdate() {
        when(traineeDao.findById(99L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () ->
                service.updateTraineeProfile(99L, "Ana", "Lopez", LocalDate.now(), "x", true));

        verify(traineeDao, never()).update(any());
    }

    @Test
    void updateTraineeProfile_sinIdONombre_lanzaValidationException() {
        assertThrows(ValidationException.class, () ->
                service.updateTraineeProfile(null, "Ana", "Lopez", LocalDate.now(), "x", true));
        assertThrows(ValidationException.class, () ->
                service.updateTraineeProfile(1L, " ", "Lopez", LocalDate.now(), "x", true));

        verify(traineeDao, never()).findById(any());
    }

    @Test
    void setTraineeActive_cambiaDeEstado() {
        Trainee trainee = traineeWith(1L, true);
        when(traineeDao.findByUsername("Ana.Lopez")).thenReturn(Optional.of(trainee));

        service.setTraineeActive("Ana.Lopez", false);

        assertFalse(trainee.getUser().isActive());
    }

    @Test
    void setTraineeActive_alMismoEstado_lanzaConflictException_noIdempotente() {
        when(traineeDao.findByUsername("Ana.Lopez")).thenReturn(Optional.of(traineeWith(1L, true)));

        assertThrows(ConflictException.class, () -> service.setTraineeActive("Ana.Lopez", true));
    }

    @Test
    void setTraineeActive_siNoExiste_lanzaEntityNotFound() {
        when(traineeDao.findByUsername("Nadie")).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> service.setTraineeActive("Nadie", true));
    }

    @Test
    void deleteTraineeProfile_resuelvePorUsernameYDelegaEnElDao() {
        when(traineeDao.findByUsername("Ana.Lopez")).thenReturn(Optional.of(traineeWith(5L, true)));

        service.deleteTraineeProfile("Ana.Lopez");

        verify(traineeDao, times(1)).delete(5L);
    }

    @Test
    void deleteTraineeProfile_siNoExiste_lanzaEntityNotFoundYNoBorraNada() {
        when(traineeDao.findByUsername("Nadie")).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> service.deleteTraineeProfile("Nadie"));

        verify(traineeDao, never()).delete(any());
        verifyNoInteractions(workloadNotifier);
    }

    @Test
    void getTraineeByUsername_devuelveElPerfil() {
        Trainee trainee = traineeWith(1L, true);
        when(traineeDao.findByUsername("Ana.Lopez")).thenReturn(Optional.of(trainee));

        assertEquals(Optional.of(trainee), service.getTraineeByUsername("Ana.Lopez"));
    }

    @Test
    void getTraineeByUsername_siNoExiste_devuelveVacio() {
        when(traineeDao.findByUsername("Nadie")).thenReturn(Optional.empty());

        assertTrue(service.getTraineeByUsername("Nadie").isEmpty());
    }

    @Test
    void getAllTrainees_delegaEnElDao() {
        List<Trainee> all = List.of(new Trainee(), new Trainee());
        when(traineeDao.findAll()).thenReturn(all);

        assertEquals(all, service.getAllTrainees());
    }

    @Test
    void updateTraineeTrainers_reemplazaLaColeccionConLosTrainersPedidos() {
        Trainee trainee = traineeWith(1L, true);
        Trainer t7 = new Trainer(new User("A", "B", "a.b", "hash", true), new TrainingType("YOGA"));
        t7.setId(7L);
        when(traineeDao.findByUsername("Ana.Lopez")).thenReturn(Optional.of(trainee));
        when(trainerDao.findById(7L)).thenReturn(Optional.of(t7));

        List<Trainer> result = service.updateTraineeTrainers("Ana.Lopez", List.of(7L));

        assertEquals(1, result.size());
        assertTrue(trainee.getTrainers().contains(t7));
    }

    @Test
    void updateTraineeTrainers_conTrainerInexistente_lanzaEntityNotFoundException() {
        when(traineeDao.findByUsername("Ana.Lopez")).thenReturn(Optional.of(traineeWith(1L, true)));
        when(trainerDao.findById(99L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () ->
                service.updateTraineeTrainers("Ana.Lopez", List.of(99L)));
    }

    @Test
    void updateTraineeTrainers_conListaNula_lanzaValidationException() {
        assertThrows(ValidationException.class, () -> service.updateTraineeTrainers("Ana.Lopez", null));
    }

    // ---- integracion con trainer-workload-service -------------------------------------------------

    private Training trainingWith(Trainee trainee, String trainerUsername, boolean trainerActive, LocalDate date,
                                  int minutes) {
        Trainer trainer = new Trainer(new User("Carlos", "Diaz", trainerUsername, "hash", trainerActive),
                new TrainingType("CARDIO"));
        Training training = new Training(trainee, trainer, "Sesion", new TrainingType("CARDIO"), date, minutes);
        trainee.getTrainings().add(training);
        return training;
    }

    @Test
    void deleteTraineeProfile_avisaAlWorkloadUnDeletePorCadaTraining_despuesDeBorrar() {
        Trainee trainee = traineeWith(5L, true);
        trainingWith(trainee, "Carlos.Diaz", true, LocalDate.of(2026, 10, 16), 60);
        trainingWith(trainee, "Marta.Gil", false, LocalDate.of(2026, 11, 2), 45);
        when(traineeDao.findByUsername("Ana.Lopez")).thenReturn(Optional.of(trainee));

        service.deleteTraineeProfile("Ana.Lopez");

        InOrder order = inOrder(traineeDao, workloadNotifier);
        order.verify(traineeDao).delete(5L);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<WorkloadNotice>> sent = ArgumentCaptor.forClass(List.class);
        order.verify(workloadNotifier).send(sent.capture());
        assertEquals(2, sent.getValue().size());
        assertTrue(sent.getValue().contains(new WorkloadNotice("Carlos.Diaz", "Carlos", "Diaz", true,
                LocalDate.of(2026, 10, 16), 60, WorkloadAction.DELETE)));
        assertTrue(sent.getValue().contains(new WorkloadNotice("Marta.Gil", "Carlos", "Diaz", false,
                LocalDate.of(2026, 11, 2), 45, WorkloadAction.DELETE)));
    }

    @Test
    void deleteTraineeProfile_sinTrainings_enviaUnaListaVacia() {
        when(traineeDao.findByUsername("Ana.Lopez")).thenReturn(Optional.of(traineeWith(5L, true)));

        service.deleteTraineeProfile("Ana.Lopez");

        verify(workloadNotifier).send(List.of());
    }

    @Test
    void deleteTraineeProfile_siElAvisoFalla_propagaElErrorParaQueSeRevierta() {
        Trainee trainee = traineeWith(5L, true);
        trainingWith(trainee, "Carlos.Diaz", true, LocalDate.of(2026, 10, 16), 60);
        when(traineeDao.findByUsername("Ana.Lopez")).thenReturn(Optional.of(trainee));
        doThrow(new WorkloadUnavailableException("caido", null)).when(workloadNotifier).send(any());

        assertThrows(WorkloadUnavailableException.class, () -> service.deleteTraineeProfile("Ana.Lopez"));
    }
}
