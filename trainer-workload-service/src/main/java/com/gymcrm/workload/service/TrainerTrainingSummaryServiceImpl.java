package com.gymcrm.workload.service;

import com.gymcrm.workload.domain.ActionType;
import com.gymcrm.workload.domain.TrainerTrainingSummary;
import com.gymcrm.workload.dto.MonthlyWorkloadResponse;
import com.gymcrm.workload.dto.TrainerWorkloadResponse;
import com.gymcrm.workload.dto.WorkloadUpdateRequest;
import com.gymcrm.workload.exception.ConcurrentWorkloadUpdateException;
import com.gymcrm.workload.exception.TrainerWorkloadNotFoundException;
import com.gymcrm.workload.mapper.TrainerTrainingSummaryMapper;
import com.gymcrm.workload.repository.TrainerTrainingSummaryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntConsumer;

/**
 * Logica del microservicio sobre MongoDB. Aplica cada aviso con el flujo del enunciado y lo hace seguro frente a dos
 * cosas que en MongoDB standalone (sin transacciones entre documentos) hay que resolver a mano: que el broker entregue
 * el mismo mensaje mas de una vez, y que dos escrituras lleguen a la vez.
 *
 * <p><b>Una escritura = un documento.</b> El trainer, sus anios y meses y la marca del mensaje aplicado viven en el
 * MISMO documento, y Mongo guarda un documento de forma atomica: el cambio de horas y la marca se confirman juntos o
 * no se confirma ninguno. No hace falta transaccion.</p>
 *
 * <p><b>Concurrencia optimista.</b> Se lee el documento, se modifica en memoria y se guarda con su {@code version}. Si
 * alguien lo cambio entremedio, el guardado falla ({@link OptimisticLockingFailureException}; o
 * {@link DuplicateKeyException} si dos hilos creaban al mismo trainer nuevo) y se vuelve a empezar DESDE LA LECTURA, asi
 * el cambio ajeno nunca se pisa. En la practica casi no ocurre: los avisos de un mismo trainer llegan en orden y al
 * mismo consumidor (grupos de mensajes de ActiveMQ); el reintento es la red de seguridad para una conmutacion de
 * consumidores o dos instancias que se crucen.</p>
 *
 * <p><b>Logs en dos niveles</b> (Note 6 del enunciado), los dos con el {@code transactionId} del MDC en cada linea:
 * nivel de transaccion, una linea INFO por aviso procesado con su resultado y su duracion; nivel de operacion, lineas
 * DEBUG por cada paso interno (buscar, crear, sumar, guardar, reintentar). Con
 * {@code WORKLOAD_LOG_LEVEL=DEBUG} se ven los dos; los comandos crudos que viajan a Mongo se ven con
 * {@code logging.level.org.springframework.data.mongodb.core.MongoTemplate=DEBUG}.</p>
 */
@Service
public class TrainerTrainingSummaryServiceImpl implements TrainerTrainingSummaryService {

    /** Intentos de aplicar un aviso antes de rendirse: sobra para choques reales, y acota el trabajo si algo anda mal. */
    static final int MAX_ATTEMPTS = 10;

    private static final Logger log = LoggerFactory.getLogger(TrainerTrainingSummaryServiceImpl.class);

    private final TrainerTrainingSummaryRepository repository;
    /** Espera antes de cada reintento (recibe el numero de intento que acaba de fallar). Un parametro para los tests. */
    private final IntConsumer backoff;

    @Autowired
    public TrainerTrainingSummaryServiceImpl(TrainerTrainingSummaryRepository repository) {
        this(repository, TrainerTrainingSummaryServiceImpl::sleepWithJitter);
    }

    TrainerTrainingSummaryServiceImpl(TrainerTrainingSummaryRepository repository, IntConsumer backoff) {
        this.repository = repository;
        this.backoff = backoff;
    }

    @Override
    public WorkloadUpdateResult updateWorkload(WorkloadUpdateRequest request, String messageId) {
        if (messageId == null || messageId.isBlank()) {
            throw new IllegalArgumentException("messageId es obligatorio");
        }
        long startedAt = System.nanoTime();
        for (int attempt = 1; ; attempt++) {
            try {
                WorkloadUpdateResult result = applyOnce(request, messageId, attempt);
                logProcessed(request, messageId, result, attempt, startedAt);
                return result;
            } catch (OptimisticLockingFailureException | DuplicateKeyException conflict) {
                if (attempt == MAX_ATTEMPTS) {
                    log.error("Aviso NO aplicado: {} intentos con conflicto de concurrencia (trainer={}, mensaje={})",
                            attempt, request.trainerUsername(), messageId);
                    throw new ConcurrentWorkloadUpdateException(request.trainerUsername(), attempt, conflict);
                }
                log.debug("Conflicto de concurrencia al guardar (trainer={}, intento {}/{}, causa={}): se relee y se "
                                + "reaplica", request.trainerUsername(), attempt, MAX_ATTEMPTS,
                        conflict.getClass().getSimpleName());
                backoff.accept(attempt);
            }
        }
    }

    /**
     * Un intento completo del flujo del enunciado: (a) buscar el documento por username, (b) crearlo si no existe,
     * (c) ubicar el anio y el mes de la fecha, (d) sumar la duracion, (e) guardar. Cada intento relee el documento.
     */
    private WorkloadUpdateResult applyOnce(WorkloadUpdateRequest request, String messageId, int attempt) {
        String username = request.trainerUsername();
        YearMonth period = YearMonth.from(request.trainingDate());

        log.debug("Buscando el resumen del trainer {} (intento {})", username, attempt);
        Optional<TrainerTrainingSummary> existing = repository.findByUsername(username);

        if (existing.isPresent() && existing.get().hasProcessed(messageId)) {
            return WorkloadUpdateResult.DUPLICATE;
        }
        // Un DELETE de un trainer del que nunca hubo un aviso no tiene nada que restar. Se ignora en vez de fallar: si
        // este servicio perdio sus datos y gym-crm cancela un training viejo, rechazarlo bloquearia una operacion
        // legitima de gym-crm.
        if (existing.isEmpty() && request.actionType() == ActionType.DELETE) {
            log.warn("DELETE de un trainer sin resumen registrado, se ignora (trainer={}, periodo={})", username,
                    period);
            return WorkloadUpdateResult.IGNORED;
        }

        TrainerTrainingSummary summary = existing.orElseGet(() -> {
            log.debug("El trainer {} no tenia resumen: se crea uno nuevo", username);
            return new TrainerTrainingSummary(username, request.trainerFirstName(), request.trainerLastName(),
                    request.isActive());
        });
        // Cada aviso trae los datos vigentes del trainer: siempre se guardan los ultimos.
        summary.updateTrainerData(request.trainerFirstName(), request.trainerLastName(), request.isActive());

        int minutesBefore = summary.minutesOf(period);
        switch (request.actionType()) {
            case ADD -> summary.addMinutes(period, request.trainingDuration());
            case DELETE -> subtract(summary, period, request.trainingDuration());
        }
        log.debug("Periodo {} del trainer {}: {} min -> {} min ({} {} min)", period, username, minutesBefore,
                summary.minutesOf(period), request.actionType(), request.trainingDuration());

        // La marca viaja en el mismo documento que el cambio de horas: se guardan juntos o no se guarda nada.
        summary.markProcessed(messageId);
        TrainerTrainingSummary saved = repository.save(summary);
        log.debug("Resumen del trainer {} guardado (version {})", username, saved.getVersion());
        return WorkloadUpdateResult.APPLIED;
    }

    private void subtract(TrainerTrainingSummary summary, YearMonth period, int minutes) {
        int shortfall = summary.subtractMinutes(period, minutes);
        if (shortfall > 0) {
            log.warn("DELETE de mas: se pidio restar {} min pero el mes solo tenia {} (trainer={}, periodo={}); "
                            + "el mes queda en cero", minutes, minutes - shortfall, summary.getUsername(), period);
        }
    }

    /** Nivel de transaccion: una linea por aviso con lo que paso. Solo ids y numeros, nada sensible. */
    private void logProcessed(WorkloadUpdateRequest request, String messageId, WorkloadUpdateResult result,
                              int attempts, long startedAt) {
        long millis = (System.nanoTime() - startedAt) / 1_000_000;
        if (result == WorkloadUpdateResult.DUPLICATE) {
            log.info("Aviso {} ya aplicado antes (entrega repetida del broker): se ignora (trainer={}, {} ms)",
                    messageId, request.trainerUsername(), millis);
            return;
        }
        log.info("Aviso procesado: resultado={}, trainer={}, accion={}, minutos={}, periodo={}, mensaje={}, "
                        + "intentos={}, {} ms", result, request.trainerUsername(), request.actionType(),
                request.trainingDuration(), YearMonth.from(request.trainingDate()), messageId, attempts, millis);
    }

    @Override
    public TrainerWorkloadResponse getWorkload(String username) {
        log.debug("Consulta del workload completo: trainer={}", username);
        return TrainerTrainingSummaryMapper.toResponse(findOrThrow(username));
    }

    @Override
    public MonthlyWorkloadResponse getMonthlyWorkload(String username, int year, int month) {
        log.debug("Consulta del workload mensual: trainer={}, periodo={}-{}", username, year, month);
        return TrainerTrainingSummaryMapper.toMonthlyResponse(findOrThrow(username), YearMonth.of(year, month));
    }

    @Override
    public List<TrainerWorkloadResponse> findByName(String firstName, String lastName) {
        List<TrainerWorkloadResponse> found = repository.findByFirstNameAndLastNameOrderByUsername(firstName, lastName)
                .stream().map(TrainerTrainingSummaryMapper::toResponse).toList();
        log.debug("Busqueda por nombre y apellido: {} resultado(s)", found.size());
        return found;
    }

    private TrainerTrainingSummary findOrThrow(String username) {
        return repository.findByUsername(username).orElseThrow(() -> new TrainerWorkloadNotFoundException(username));
    }

    /** Espera corta y al azar, que crece con cada intento, para que dos escritores que chocaron no choquen de nuevo juntos. */
    private static void sleepWithJitter(int attempt) {
        try {
            Thread.sleep(ThreadLocalRandom.current().nextLong(1, 5L * attempt + 1));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
