package com.gymcrm.workload.service;

import com.gymcrm.workload.domain.ActionType;
import com.gymcrm.workload.domain.TrainerWorkload;
import com.gymcrm.workload.dto.WorkloadUpdateRequest;
import com.gymcrm.workload.exception.TrainerWorkloadNotFoundException;
import com.gymcrm.workload.repository.TrainerWorkloadRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Casos que con la base real son dificiles de provocar a proposito (el choque de dos altas
 * simultaneas, un bloqueo que expira): se simulan con un repositorio falso. Los calculos y la
 * concurrencia de verdad se prueban en {@link TrainerWorkloadServiceIntegrationTest}.
 */
@ExtendWith(MockitoExtension.class)
class TrainerWorkloadServiceImplTest {

    private static final LocalDate DATE = LocalDate.of(2026, 10, 16);
    private static final YearMonth OCTOBER = YearMonth.of(2026, 10);

    @Mock
    private TrainerWorkloadRepository repository;

    // Sin stubs: getTransaction() devuelve null y TransactionTemplate funciona igual. Alcanza para
    // ejecutar la logica del servicio sin una transaccion real.
    @Mock
    private PlatformTransactionManager transactionManager;

    private TrainerWorkloadServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new TrainerWorkloadServiceImpl(repository, transactionManager);
    }

    @Test
    @DisplayName("si el alta de un trainer nuevo choca con otra simultanea, reintenta una vez y suma sobre la fila ganadora")
    void updateWorkload_choqueDeAlta_reintentaUnaVez() {
        TrainerWorkload winner = new TrainerWorkload("John.Doe", "John", "Doe", true);
        when(repository.findForUpdateByUsername("John.Doe")).thenReturn(Optional.empty(), Optional.of(winner));
        when(repository.saveAndFlush(any(TrainerWorkload.class)))
                .thenThrow(new DataIntegrityViolationException("clave duplicada"))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.updateWorkload(request(ActionType.ADD, 60));

        verify(repository, times(2)).saveAndFlush(any(TrainerWorkload.class));
        assertThat(winner.minutesOf(OCTOBER)).isEqualTo(60);
    }

    @Test
    @DisplayName("si el reintento tambien falla, propaga el error y no reintenta una tercera vez")
    void updateWorkload_reintentoFallido_propagaElError() {
        when(repository.findForUpdateByUsername("John.Doe")).thenReturn(Optional.empty());
        when(repository.saveAndFlush(any(TrainerWorkload.class)))
                .thenThrow(new DataIntegrityViolationException("clave duplicada"));

        assertThatThrownBy(() -> service.updateWorkload(request(ActionType.ADD, 60)))
                .isInstanceOf(DataIntegrityViolationException.class);

        verify(repository, times(2)).saveAndFlush(any(TrainerWorkload.class));
    }

    @Test
    @DisplayName("un error que no es un choque de alta (p. ej. un bloqueo que expira) no se reintenta")
    void updateWorkload_otroError_noSeReintenta() {
        when(repository.findForUpdateByUsername("John.Doe"))
                .thenThrow(new CannotAcquireLockException("timeout"));

        assertThatThrownBy(() -> service.updateWorkload(request(ActionType.ADD, 60)))
                .isInstanceOf(CannotAcquireLockException.class);

        verify(repository, times(1)).findForUpdateByUsername("John.Doe");
        verify(repository, never()).saveAndFlush(any(TrainerWorkload.class));
    }

    @Test
    @DisplayName("un DELETE de un trainer sin workload se ignora: no falla ni crea una fila vacia")
    void updateWorkload_deleteDeTrainerDesconocido_noGuardaNada() {
        when(repository.findForUpdateByUsername("John.Doe")).thenReturn(Optional.empty());

        service.updateWorkload(request(ActionType.DELETE, 60));

        verify(repository, never()).saveAndFlush(any(TrainerWorkload.class));
    }

    @Test
    @DisplayName("un DELETE de mas deja el mes en cero sin fallar")
    void updateWorkload_deleteDeMas_dejaElMesEnCero() {
        TrainerWorkload existing = new TrainerWorkload("John.Doe", "John", "Doe", true);
        existing.addMinutes(OCTOBER, 30);
        when(repository.findForUpdateByUsername("John.Doe")).thenReturn(Optional.of(existing));

        service.updateWorkload(request(ActionType.DELETE, 60));

        assertThat(existing.minutesOf(OCTOBER)).isZero();
        verify(repository).saveAndFlush(existing);
    }

    @Test
    @DisplayName("cada aviso actualiza el nombre y el estado del trainer con los ultimos datos recibidos")
    void updateWorkload_actualizaLosDatosDelTrainer() {
        TrainerWorkload existing = new TrainerWorkload("John.Doe", "John", "Doe", true);
        when(repository.findForUpdateByUsername("John.Doe")).thenReturn(Optional.of(existing));

        service.updateWorkload(new WorkloadUpdateRequest("John.Doe", "Johnny", "Smith", false, DATE, 45,
                ActionType.ADD));

        assertThat(existing.getFirstName()).isEqualTo("Johnny");
        assertThat(existing.getLastName()).isEqualTo("Smith");
        assertThat(existing.isActive()).isFalse();
        assertThat(existing.minutesOf(OCTOBER)).isEqualTo(45);
    }

    @Test
    @DisplayName("consultar un trainer sin avisos lanza TrainerWorkloadNotFoundException")
    void consultas_deTrainerDesconocido_lanzanNotFound() {
        when(repository.findById("Nadie.Existe")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getWorkload("Nadie.Existe"))
                .isInstanceOf(TrainerWorkloadNotFoundException.class)
                .hasMessageContaining("Nadie.Existe");
        assertThatThrownBy(() -> service.getMonthlyWorkload("Nadie.Existe", 2026, 10))
                .isInstanceOf(TrainerWorkloadNotFoundException.class);
    }

    @Test
    @DisplayName("las consultas devuelven las horas del trainer ya armadas")
    void consultas_devuelvenLasHoras() {
        TrainerWorkload existing = new TrainerWorkload("John.Doe", "John", "Doe", true);
        existing.addMinutes(OCTOBER, 90);
        when(repository.findById("John.Doe")).thenReturn(Optional.of(existing));

        assertThat(service.getWorkload("John.Doe").years()).hasSize(1);
        assertThat(service.getMonthlyWorkload("John.Doe", 2026, 10).trainingSummaryDuration()).isEqualTo(90);
        assertThat(service.getMonthlyWorkload("John.Doe", 2026, 11).trainingSummaryDuration()).isZero();
    }

    private static WorkloadUpdateRequest request(ActionType action, int minutes) {
        return new WorkloadUpdateRequest("John.Doe", "John", "Doe", true, DATE, minutes, action);
    }
}
