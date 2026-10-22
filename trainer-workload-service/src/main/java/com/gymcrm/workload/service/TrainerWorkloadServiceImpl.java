package com.gymcrm.workload.service;

import com.gymcrm.workload.domain.ActionType;
import com.gymcrm.workload.domain.ProcessedMessage;
import com.gymcrm.workload.domain.TrainerWorkload;
import com.gymcrm.workload.dto.MonthlyWorkloadResponse;
import com.gymcrm.workload.dto.TrainerWorkloadResponse;
import com.gymcrm.workload.dto.WorkloadUpdateRequest;
import com.gymcrm.workload.exception.TrainerWorkloadNotFoundException;
import com.gymcrm.workload.mapper.TrainerWorkloadMapper;
import com.gymcrm.workload.repository.ProcessedMessageRepository;
import com.gymcrm.workload.repository.TrainerWorkloadRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.YearMonth;
import java.util.Optional;

/**
 * Logica del microservicio. Las lecturas usan {@code @Transactional(readOnly = true)}; la escritura
 * maneja la transaccion a mano con {@link TransactionTemplate} por una razon concreta: el reintento
 * (ver {@link #updateWorkload}) tiene que ocurrir FUERA de la transaccion que fallo, y con la
 * anotacion el commit se haria despues de salir del metodo, donde ya no se puede atrapar nada.
 */
@Service
public class TrainerWorkloadServiceImpl implements TrainerWorkloadService {

    private static final Logger log = LoggerFactory.getLogger(TrainerWorkloadServiceImpl.class);

    private final TrainerWorkloadRepository repository;
    private final ProcessedMessageRepository processedMessages;
    private final TransactionTemplate transaction;

    public TrainerWorkloadServiceImpl(TrainerWorkloadRepository repository,
                                      ProcessedMessageRepository processedMessages,
                                      PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.processedMessages = processedMessages;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /**
     * Aplica el aviso de un mensaje UNA sola vez, aunque el broker lo entregue varias: si su id ya esta marcado como
     * procesado se ignora; si no, el cambio de horas y la marca se confirman en la misma transaccion.
     */
    @Override
    public void updateWorkload(WorkloadUpdateRequest request, String messageId) {
        runWithInsertRetry(request.trainerUsername(), () -> applyOnce(request, messageId));
    }

    /**
     * Dos avisos simultaneos del MISMO trainer se serializan con un bloqueo de fila (ver
     * {@link TrainerWorkloadRepository#findForUpdateByUsername}). Queda un caso que el bloqueo no
     * cubre: si el trainer es NUEVO no hay fila que bloquear, asi que dos avisos pueden intentar crearla
     * a la vez y el segundo choca con la clave primaria. Por eso, ante ese choque se reintenta UNA vez
     * en una transaccion nueva: ahora la fila ya existe, se bloquea y se actualiza normalmente.
     */
    private void runWithInsertRetry(String trainerUsername, Runnable change) {
        try {
            transaction.executeWithoutResult(status -> change.run());
        } catch (DataIntegrityViolationException firstInsertRace) {
            log.debug("Aviso simultaneo de un trainer nuevo (trainer={}): se reintenta una vez", trainerUsername);
            transaction.executeWithoutResult(status -> change.run());
        }
    }

    private void applyOnce(WorkloadUpdateRequest request, String messageId) {
        if (processedMessages.existsById(messageId)) {
            log.info("Mensaje {} ya aplicado antes (entrega repetida del broker): se ignora", messageId);
            return;
        }
        applyChange(request);
        // Misma transaccion que el cambio de horas: la marca existe si y solo si el cambio se aplico.
        processedMessages.saveAndFlush(new ProcessedMessage(messageId, Instant.now()));
    }

    private void applyChange(WorkloadUpdateRequest request) {
        YearMonth period = YearMonth.from(request.trainingDate());
        Optional<TrainerWorkload> existing = repository.findForUpdateByUsername(request.trainerUsername());

        // Un DELETE de un trainer del que nunca hubo un aviso no tiene nada que restar. Se ignora en vez
        // de fallar: si este servicio se reinicio (la base es en memoria) y gym-crm cancela un training
        // viejo, rechazarlo bloquearia una operacion legitima de gym-crm.
        if (existing.isEmpty() && request.actionType() == ActionType.DELETE) {
            log.warn("DELETE de un trainer sin workload registrado, se ignora (trainer={}, periodo={})",
                    request.trainerUsername(), period);
            return;
        }

        TrainerWorkload workload = existing.orElseGet(() -> new TrainerWorkload(request.trainerUsername(),
                request.trainerFirstName(), request.trainerLastName(), request.isActive()));
        // Cada aviso trae los datos vigentes del trainer: siempre se guardan los ultimos.
        workload.updateTrainerData(request.trainerFirstName(), request.trainerLastName(), request.isActive());

        switch (request.actionType()) {
            case ADD -> workload.addMinutes(period, request.trainingDuration());
            case DELETE -> subtract(workload, period, request.trainingDuration());
        }

        // saveAndFlush (y no save): fuerza el INSERT/UPDATE ahora, dentro de la transaccion, para que un
        // choque de clave se detecte aca y no recien en el commit.
        repository.saveAndFlush(workload);
        log.info("Workload actualizado: trainer={}, periodo={}, accion={}, minutos={}",
                request.trainerUsername(), period, request.actionType(), request.trainingDuration());
    }

    private void subtract(TrainerWorkload workload, YearMonth period, int minutes) {
        int shortfall = workload.subtractMinutes(period, minutes);
        if (shortfall > 0) {
            log.warn("DELETE de mas: se pidio restar {} min pero el mes solo tenia {} (trainer={}, periodo={}); "
                            + "el mes queda en cero", minutes, minutes - shortfall, workload.getUsername(), period);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public TrainerWorkloadResponse getWorkload(String username) {
        log.debug("Consulta del workload completo: trainer={}", username);
        return TrainerWorkloadMapper.toResponse(findOrThrow(username));
    }

    @Override
    @Transactional(readOnly = true)
    public MonthlyWorkloadResponse getMonthlyWorkload(String username, int year, int month) {
        log.debug("Consulta del workload mensual: trainer={}, periodo={}-{}", username, year, month);
        return TrainerWorkloadMapper.toMonthlyResponse(findOrThrow(username), YearMonth.of(year, month));
    }

    private TrainerWorkload findOrThrow(String username) {
        return repository.findById(username).orElseThrow(() -> new TrainerWorkloadNotFoundException(username));
    }
}
