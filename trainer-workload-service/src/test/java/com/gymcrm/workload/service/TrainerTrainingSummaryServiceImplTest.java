package com.gymcrm.workload.service;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.gymcrm.workload.domain.ActionType;
import com.gymcrm.workload.domain.TrainerTrainingSummary;
import com.gymcrm.workload.dto.WorkloadUpdateRequest;
import com.gymcrm.workload.exception.ConcurrentWorkloadUpdateException;
import com.gymcrm.workload.exception.TrainerWorkloadNotFoundException;
import com.gymcrm.workload.repository.TrainerTrainingSummaryRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * El flujo del enunciado (buscar, crear si no existe, ubicar el anio y el mes, sumar, guardar), la idempotencia, los
 * reintentos ante choques y los logs de dos niveles, con un repositorio falso: sin Spring ni base de datos, en
 * milisegundos. Con Mongo de verdad (y varios hilos) se prueba en {@link TrainerTrainingSummaryServiceMongoTest}.
 */
@ExtendWith(MockitoExtension.class)
class TrainerTrainingSummaryServiceImplTest {

    private static final LocalDate DATE = LocalDate.of(2026, 10, 16);
    private static final YearMonth OCTOBER = YearMonth.of(2026, 10);
    private static final String MESSAGE = "ID:host-1:1:1:1:1";

    @Mock
    private TrainerTrainingSummaryRepository repository;

    private final AtomicInteger backoffCalls = new AtomicInteger();
    private TrainerTrainingSummaryServiceImpl service;
    private ListAppender<ILoggingEvent> logs;
    private Logger serviceLogger;
    private Level originalLevel;

    @BeforeEach
    void setUp() {
        service = new TrainerTrainingSummaryServiceImpl(repository, attempt -> backoffCalls.incrementAndGet());
        serviceLogger = (Logger) LoggerFactory.getLogger(TrainerTrainingSummaryServiceImpl.class);
        originalLevel = serviceLogger.getLevel();
        serviceLogger.setLevel(Level.DEBUG);
        logs = new ListAppender<>();
        logs.start();
        serviceLogger.addAppender(logs);
        MDC.put("transactionId", "tx-0001-test");
    }

    @AfterEach
    void tearDown() {
        serviceLogger.detachAppender(logs);
        serviceLogger.setLevel(originalLevel);
        MDC.clear();
    }

    private static WorkloadUpdateRequest request(ActionType action, int minutes) {
        return request(action, minutes, DATE);
    }

    private static WorkloadUpdateRequest request(ActionType action, int minutes, LocalDate date) {
        return new WorkloadUpdateRequest("John.Doe", "John", "Doe", true, date, minutes, action);
    }

    private static TrainerTrainingSummary existing(int octoberMinutes) {
        TrainerTrainingSummary summary = new TrainerTrainingSummary("John.Doe", "John", "Doe", true);
        if (octoberMinutes > 0) {
            summary.addMinutes(OCTOBER, octoberMinutes);
        }
        return summary;
    }

    /** El documento que el servicio le paso a {@code save} (el ultimo). */
    private TrainerTrainingSummary saved() {
        ArgumentCaptor<TrainerTrainingSummary> captor = ArgumentCaptor.forClass(TrainerTrainingSummary.class);
        verify(repository, org.mockito.Mockito.atLeastOnce()).save(captor.capture());
        return captor.getValue();
    }

    private void saveReturnsItsArgument() {
        when(repository.save(any(TrainerTrainingSummary.class))).thenAnswer(call -> call.getArgument(0));
    }

    // ---- flujo del enunciado (puntos 3.a a 3.e) ----

    @Test
    @DisplayName("3.b: si el trainer no existe, crea el documento con el anio y el mes de la fecha y la duracion")
    void updateWorkload_trainerNuevo_creaElDocumento() {
        when(repository.findByUsername("John.Doe")).thenReturn(Optional.empty());
        saveReturnsItsArgument();

        WorkloadUpdateResult result = service.updateWorkload(request(ActionType.ADD, 60), MESSAGE);

        assertThat(result).isEqualTo(WorkloadUpdateResult.APPLIED);
        TrainerTrainingSummary created = saved();
        assertThat(created.getUsername()).isEqualTo("John.Doe");
        assertThat(created.getFirstName()).isEqualTo("John");
        assertThat(created.getLastName()).isEqualTo("Doe");
        assertThat(created.isActive()).isTrue();
        assertThat(created.getYears()).hasSize(1);
        assertThat(created.getYears().get(0).getYear()).isEqualTo(2026);
        assertThat(created.getYears().get(0).getMonths().get(0).getMonth()).isEqualTo(10);
        assertThat(created.minutesOf(OCTOBER)).isEqualTo(60);
    }

    @Test
    @DisplayName("3.c y 3.d: si existe y el mes ya tiene horas, suma la duracion al valor que habia (formula del enunciado)")
    void updateWorkload_mesExistente_sumaLaDuracion() {
        when(repository.findByUsername("John.Doe")).thenReturn(Optional.of(existing(60)));
        saveReturnsItsArgument();

        service.updateWorkload(request(ActionType.ADD, 30), MESSAGE);

        assertThat(saved().minutesOf(OCTOBER)).isEqualTo(90);
        assertThat(saved().getYears()).hasSize(1);
        assertThat(saved().getYears().get(0).getMonths()).hasSize(1);
    }

    @Test
    @DisplayName("si existe pero el mes (o el anio) de la fecha no, los agrega sin tocar los demas")
    void updateWorkload_mesNuevo_loAgregaSinTocarLosOtros() {
        when(repository.findByUsername("John.Doe")).thenReturn(Optional.of(existing(60)));
        saveReturnsItsArgument();

        service.updateWorkload(request(ActionType.ADD, 45, LocalDate.of(2027, 1, 5)), MESSAGE);

        assertThat(saved().minutesOf(OCTOBER)).isEqualTo(60);
        assertThat(saved().minutesOf(YearMonth.of(2027, 1))).isEqualTo(45);
        assertThat(saved().getYears()).hasSize(2);
    }

    @Test
    @DisplayName("el anio y el mes salen de la fecha del training, tambien en los bordes")
    void updateWorkload_bordesDeMes_usaLaFechaDelTraining() {
        when(repository.findByUsername("John.Doe")).thenReturn(Optional.empty());
        saveReturnsItsArgument();

        service.updateWorkload(request(ActionType.ADD, 10, LocalDate.of(2026, 12, 31)), MESSAGE);

        assertThat(saved().minutesOf(YearMonth.of(2026, 12))).isEqualTo(10);
        assertThat(saved().minutesOf(YearMonth.of(2027, 1))).isZero();
    }

    @Test
    @DisplayName("cada aviso trae los datos vigentes del trainer: se guardan los ultimos")
    void updateWorkload_actualizaNombreApellidoYEstado() {
        when(repository.findByUsername("John.Doe")).thenReturn(Optional.of(existing(60)));
        saveReturnsItsArgument();

        service.updateWorkload(new WorkloadUpdateRequest("John.Doe", "Johnny", "Doe-Smith", false, DATE, 10,
                ActionType.ADD), MESSAGE);

        assertThat(saved().getFirstName()).isEqualTo("Johnny");
        assertThat(saved().getLastName()).isEqualTo("Doe-Smith");
        assertThat(saved().isActive()).isFalse();
    }

    @Test
    @DisplayName("DELETE resta la duracion del mes")
    void updateWorkload_delete_restaLaDuracion() {
        when(repository.findByUsername("John.Doe")).thenReturn(Optional.of(existing(100)));
        saveReturnsItsArgument();

        WorkloadUpdateResult result = service.updateWorkload(request(ActionType.DELETE, 40), MESSAGE);

        assertThat(result).isEqualTo(WorkloadUpdateResult.APPLIED);
        assertThat(saved().minutesOf(OCTOBER)).isEqualTo(60);
    }

    @Test
    @DisplayName("DELETE de mas deja el mes en cero (nunca negativo) y avisa con un WARN")
    void updateWorkload_deleteDeMas_dejaEnCeroYAvisa() {
        when(repository.findByUsername("John.Doe")).thenReturn(Optional.of(existing(30)));
        saveReturnsItsArgument();

        service.updateWorkload(request(ActionType.DELETE, 50), MESSAGE);

        assertThat(saved().minutesOf(OCTOBER)).isZero();
        assertThat(logs.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).contains("DELETE de mas").contains("50").contains("30");
        });
    }

    @Test
    @DisplayName("DELETE de un trainer que nunca tuvo un aviso se ignora: no crea nada ni falla")
    void updateWorkload_deleteDeTrainerDesconocido_seIgnora() {
        when(repository.findByUsername("John.Doe")).thenReturn(Optional.empty());

        WorkloadUpdateResult result = service.updateWorkload(request(ActionType.DELETE, 50), MESSAGE);

        assertThat(result).isEqualTo(WorkloadUpdateResult.IGNORED);
        verify(repository, never()).save(any());
        assertThat(logs.list).anySatisfy(event -> assertThat(event.getLevel()).isEqualTo(Level.WARN));
    }

    // ---- idempotencia ----

    @Test
    @DisplayName("el mensaje queda marcado como aplicado en el mismo documento que guarda el cambio de horas")
    void updateWorkload_marcaElMensajeEnElMismoDocumento() {
        when(repository.findByUsername("John.Doe")).thenReturn(Optional.empty());
        saveReturnsItsArgument();

        service.updateWorkload(request(ActionType.ADD, 60), MESSAGE);

        assertThat(saved().hasProcessed(MESSAGE)).isTrue();
    }

    @Test
    @DisplayName("un mensaje ya aplicado (entrega repetida del broker) no suma dos veces y no escribe nada")
    void updateWorkload_mensajeRepetido_noSeAplicaDeNuevo() {
        TrainerTrainingSummary alreadyApplied = existing(60);
        alreadyApplied.markProcessed(MESSAGE);
        when(repository.findByUsername("John.Doe")).thenReturn(Optional.of(alreadyApplied));

        WorkloadUpdateResult result = service.updateWorkload(request(ActionType.ADD, 60), MESSAGE);

        assertThat(result).isEqualTo(WorkloadUpdateResult.DUPLICATE);
        assertThat(alreadyApplied.minutesOf(OCTOBER)).isEqualTo(60);
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("un mensaje distinto con los mismos datos SI se aplica: dos entrenamientos iguales son dos entrenamientos")
    void updateWorkload_otroMensajeIgual_seAplica() {
        TrainerTrainingSummary summary = existing(60);
        summary.markProcessed("ID:otro-mensaje");
        when(repository.findByUsername("John.Doe")).thenReturn(Optional.of(summary));
        saveReturnsItsArgument();

        service.updateWorkload(request(ActionType.ADD, 60), MESSAGE);

        assertThat(saved().minutesOf(OCTOBER)).isEqualTo(120);
    }

    @Test
    @DisplayName("el id del mensaje es obligatorio: sin el no se podria garantizar la idempotencia")
    void updateWorkload_sinMessageId_falla() {
        assertThatThrownBy(() -> service.updateWorkload(request(ActionType.ADD, 60), " "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.updateWorkload(request(ActionType.ADD, 60), null))
                .isInstanceOf(IllegalArgumentException.class);
        verify(repository, never()).findByUsername(any());
    }

    // ---- concurrencia: choques y reintentos ----

    @Test
    @DisplayName("si otro escritor cambio el documento, relee y reaplica: el cambio ajeno NO se pierde")
    void updateWorkload_choqueDeVersion_releeYReaplica() {
        TrainerTrainingSummary stale = existing(60);
        TrainerTrainingSummary fresh = existing(100); // otro escritor ya sumo 40 mas
        when(repository.findByUsername("John.Doe")).thenReturn(Optional.of(stale), Optional.of(fresh));
        when(repository.save(any(TrainerTrainingSummary.class)))
                .thenThrow(new OptimisticLockingFailureException("version vieja"))
                .thenAnswer(call -> call.getArgument(0));

        WorkloadUpdateResult result = service.updateWorkload(request(ActionType.ADD, 30), MESSAGE);

        assertThat(result).isEqualTo(WorkloadUpdateResult.APPLIED);
        verify(repository, times(2)).save(any());
        assertThat(fresh.minutesOf(OCTOBER)).isEqualTo(130);
        assertThat(backoffCalls.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("si dos altas del mismo trainer nuevo chocan por clave duplicada, reintenta y suma sobre la ganadora")
    void updateWorkload_altaSimultanea_reintentaYSumaSobreLaGanadora() {
        TrainerTrainingSummary winner = existing(60);
        when(repository.findByUsername("John.Doe")).thenReturn(Optional.empty(), Optional.of(winner));
        when(repository.save(any(TrainerTrainingSummary.class)))
                .thenThrow(new DuplicateKeyException("clave duplicada"))
                .thenAnswer(call -> call.getArgument(0));

        service.updateWorkload(request(ActionType.ADD, 30), MESSAGE);

        assertThat(winner.minutesOf(OCTOBER)).isEqualTo(90);
    }

    @Test
    @DisplayName("si el choque fue porque otro consumidor ya aplico ESTE mismo mensaje, el reintento lo detecta y no suma")
    void updateWorkload_choqueConElMismoMensaje_alReintentarEsDuplicado() {
        TrainerTrainingSummary appliedByOther = existing(60);
        appliedByOther.markProcessed(MESSAGE);
        when(repository.findByUsername("John.Doe")).thenReturn(Optional.of(existing(0)), Optional.of(appliedByOther));
        when(repository.save(any(TrainerTrainingSummary.class))).thenThrow(new OptimisticLockingFailureException("v"));

        WorkloadUpdateResult result = service.updateWorkload(request(ActionType.ADD, 60), MESSAGE);

        assertThat(result).isEqualTo(WorkloadUpdateResult.DUPLICATE);
        assertThat(appliedByOther.minutesOf(OCTOBER)).isEqualTo(60);
        verify(repository, times(1)).save(any());
    }

    @Test
    @DisplayName("si los choques no paran, se rinde tras el maximo de intentos con una excepcion que conserva la causa")
    void updateWorkload_choquesSinFin_seRindeConUnaExcepcionPropia() {
        OptimisticLockingFailureException conflict = new OptimisticLockingFailureException("version vieja");
        when(repository.findByUsername("John.Doe")).thenAnswer(call -> Optional.of(existing(60)));
        when(repository.save(any(TrainerTrainingSummary.class))).thenThrow(conflict);

        assertThatThrownBy(() -> service.updateWorkload(request(ActionType.ADD, 30), MESSAGE))
                .isInstanceOf(ConcurrentWorkloadUpdateException.class)
                .hasCause(conflict)
                .hasMessageContaining("John.Doe")
                .hasMessageContaining(String.valueOf(TrainerTrainingSummaryServiceImpl.MAX_ATTEMPTS));

        verify(repository, times(TrainerTrainingSummaryServiceImpl.MAX_ATTEMPTS)).save(any());
        assertThat(backoffCalls.get()).isEqualTo(TrainerTrainingSummaryServiceImpl.MAX_ATTEMPTS - 1);
        assertThat(logs.list).anySatisfy(event -> assertThat(event.getLevel()).isEqualTo(Level.ERROR));
    }

    @Test
    @DisplayName("la espera real entre reintentos es corta y no falla (cubre el backoff por defecto)")
    void updateWorkload_conElBackoffPorDefecto_reintenta() {
        TrainerTrainingSummaryServiceImpl withDefaultBackoff = new TrainerTrainingSummaryServiceImpl(repository);
        when(repository.findByUsername("John.Doe")).thenAnswer(call -> Optional.of(existing(60)));
        when(repository.save(any(TrainerTrainingSummary.class)))
                .thenThrow(new OptimisticLockingFailureException("v"))
                .thenAnswer(call -> call.getArgument(0));

        assertThat(withDefaultBackoff.updateWorkload(request(ActionType.ADD, 30), MESSAGE))
                .isEqualTo(WorkloadUpdateResult.APPLIED);
    }

    @Test
    @DisplayName("si el hilo se interrumpe mientras espera para reintentar, conserva la interrupcion y sigue (apagado del servicio)")
    void updateWorkload_hiloInterrumpidoEnLaEspera_conservaLaInterrupcion() {
        TrainerTrainingSummaryServiceImpl withDefaultBackoff = new TrainerTrainingSummaryServiceImpl(repository);
        when(repository.findByUsername("John.Doe")).thenAnswer(call -> Optional.of(existing(60)));
        when(repository.save(any(TrainerTrainingSummary.class)))
                .thenThrow(new OptimisticLockingFailureException("v"))
                .thenAnswer(call -> call.getArgument(0));
        Thread.currentThread().interrupt();

        try {
            withDefaultBackoff.updateWorkload(request(ActionType.ADD, 30), MESSAGE);

            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted(); // limpia la marca para no contaminar a otros tests del mismo hilo
        }
    }

    // ---- manejo de errores ----

    @Test
    @DisplayName("si la base no responde, el error sale tal cual y SIN reintentar: lo reintenta la cola con su espera")
    void updateWorkload_baseCaida_propagaSinReintentar() {
        DataAccessResourceFailureException down = new DataAccessResourceFailureException("sin servidor");
        when(repository.findByUsername("John.Doe")).thenThrow(down);

        assertThatThrownBy(() -> service.updateWorkload(request(ActionType.ADD, 30), MESSAGE)).isSameAs(down);
        verify(repository, times(1)).findByUsername("John.Doe");
        assertThat(backoffCalls.get()).isZero();
    }

    // ---- consultas ----

    @Test
    @DisplayName("consulta el resumen completo: datos del trainer y anios con sus meses")
    void getWorkload_devuelveElResumen() {
        TrainerTrainingSummary summary = existing(60);
        summary.addMinutes(YearMonth.of(2027, 2), 15);
        when(repository.findByUsername("John.Doe")).thenReturn(Optional.of(summary));

        var response = service.getWorkload("John.Doe");

        assertThat(response.trainerUsername()).isEqualTo("John.Doe");
        assertThat(response.trainerStatus()).isTrue();
        assertThat(response.years()).hasSize(2);
        assertThat(response.years().get(0).months().get(0).trainingSummaryDuration()).isEqualTo(60);
    }

    @Test
    @DisplayName("un trainer sin avisos no existe: 404 en la API")
    void getWorkload_desconocido_lanzaNotFound() {
        when(repository.findByUsername("Nadie")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getWorkload("Nadie")).isInstanceOf(TrainerWorkloadNotFoundException.class);
        assertThatThrownBy(() -> service.getMonthlyWorkload("Nadie", 2026, 10))
                .isInstanceOf(TrainerWorkloadNotFoundException.class);
    }

    @Test
    @DisplayName("consulta las horas de un mes: las que tuvo, o cero si no tuvo")
    void getMonthlyWorkload_devuelveLasHorasODeCero() {
        when(repository.findByUsername("John.Doe")).thenReturn(Optional.of(existing(60)));

        assertThat(service.getMonthlyWorkload("John.Doe", 2026, 10).trainingSummaryDuration()).isEqualTo(60);
        assertThat(service.getMonthlyWorkload("John.Doe", 2026, 11).trainingSummaryDuration()).isZero();
    }

    @Test
    @DisplayName("busca por nombre y apellido y devuelve los resumenes de todos los que coinciden")
    void findByName_devuelveLosQueCoinciden() {
        when(repository.findByFirstNameAndLastNameOrderByUsername("John", "Doe"))
                .thenReturn(List.of(existing(60), new TrainerTrainingSummary("John.Doe2", "John", "Doe", true)));

        var found = service.findByName("John", "Doe");

        assertThat(found).extracting(response -> response.trainerUsername()).containsExactly("John.Doe", "John.Doe2");
    }

    @Test
    @DisplayName("la busqueda por nombre sin coincidencias devuelve una lista vacia, no un error")
    void findByName_sinCoincidencias_devuelveVacio() {
        when(repository.findByFirstNameAndLastNameOrderByUsername("Nadie", "Nada")).thenReturn(List.of());

        assertThat(service.findByName("Nadie", "Nada")).isEmpty();
    }

    // ---- logs de dos niveles ----

    @Test
    @DisplayName("nivel de transaccion: una linea INFO por aviso con el resultado, y el transactionId en el MDC")
    void logs_nivelDeTransaccion_unaLineaInfoPorAviso() {
        when(repository.findByUsername("John.Doe")).thenReturn(Optional.empty());
        saveReturnsItsArgument();

        service.updateWorkload(request(ActionType.ADD, 60), MESSAGE);

        List<ILoggingEvent> info = logs.list.stream().filter(event -> event.getLevel() == Level.INFO).toList();
        assertThat(info).hasSize(1);
        assertThat(info.get(0).getFormattedMessage()).contains("resultado=APPLIED").contains("trainer=John.Doe")
                .contains("accion=ADD").contains("minutos=60").contains("periodo=2026-10").contains(MESSAGE)
                .contains("intentos=1");
        assertThat(info.get(0).getMDCPropertyMap()).containsEntry("transactionId", "tx-0001-test");
    }

    @Test
    @DisplayName("nivel de operacion: cada paso interno (buscar, crear, sumar, guardar) queda en DEBUG")
    void logs_nivelDeOperacion_cadaPasoEnDebug() {
        when(repository.findByUsername("John.Doe")).thenReturn(Optional.empty());
        saveReturnsItsArgument();

        service.updateWorkload(request(ActionType.ADD, 60), MESSAGE);

        List<String> debug = logs.list.stream().filter(event -> event.getLevel() == Level.DEBUG)
                .map(ILoggingEvent::getFormattedMessage).toList();
        assertThat(debug).anySatisfy(line -> assertThat(line).contains("Buscando el resumen").contains("John.Doe"));
        assertThat(debug).anySatisfy(line -> assertThat(line).contains("se crea uno nuevo"));
        assertThat(debug).anySatisfy(line -> assertThat(line).contains("0 min -> 60 min"));
        assertThat(debug).anySatisfy(line -> assertThat(line).contains("guardado").contains("version"));
        assertThat(logs.list).allSatisfy(event ->
                assertThat(event.getMDCPropertyMap()).containsEntry("transactionId", "tx-0001-test"));
    }

    @Test
    @DisplayName("con el nivel en INFO solo se ve el nivel de transaccion: el detalle por operacion no hace ruido")
    void logs_conNivelInfo_noSeVeElDetalle() {
        serviceLogger.setLevel(Level.INFO);
        when(repository.findByUsername("John.Doe")).thenReturn(Optional.empty());
        saveReturnsItsArgument();

        service.updateWorkload(request(ActionType.ADD, 60), MESSAGE);

        assertThat(logs.list).hasSize(1);
        assertThat(logs.list.get(0).getLevel()).isEqualTo(Level.INFO);
    }

    @Test
    @DisplayName("un mensaje repetido se loguea como tal, y un choque de concurrencia queda en DEBUG con su causa")
    void logs_duplicadoYConflicto() {
        TrainerTrainingSummary applied = existing(60);
        applied.markProcessed(MESSAGE);
        when(repository.findByUsername("John.Doe")).thenReturn(Optional.of(existing(0)), Optional.of(applied));
        when(repository.save(any(TrainerTrainingSummary.class))).thenThrow(new OptimisticLockingFailureException("v"));

        service.updateWorkload(request(ActionType.ADD, 60), MESSAGE);

        assertThat(logs.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.DEBUG);
            assertThat(event.getFormattedMessage()).contains("Conflicto de concurrencia")
                    .contains("OptimisticLockingFailureException");
        });
        assertThat(logs.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.INFO);
            assertThat(event.getFormattedMessage()).contains("ya aplicado antes").contains(MESSAGE);
        });
    }
}
