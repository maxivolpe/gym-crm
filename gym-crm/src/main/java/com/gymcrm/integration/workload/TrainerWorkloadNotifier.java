package com.gymcrm.integration.workload;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;

/**
 * Publica los avisos para trainer-workload-service DENTRO de la transaccion de negocio, con semantica estricta: el cambio
 * en gym-crm y la publicacion del aviso en el broker se confirman juntos o ninguno se confirma.
 *
 * <ul>
 *   <li>Si un aviso no se publica, la excepcion sale, Spring hace rollback de la base y el cliente recibe el error
 *       (503, 504 o 502): la operacion no se realizo.</li>
 *   <li>Como son <b>varios</b> avisos (borrar un trainee con N trainings manda N), puede fallar el 3 habiendo
 *       entregado ya 2. Esos 2 quedaron en la cola mientras la base hace rollback, asi que
 *       se <b>compensan</b>: se publica el aviso inverso (un ADD publicado se deshace con un DELETE). Ambos viajan
 *       con el mismo grupo (el trainer), asi que el consumidor los procesa en ese orden y las horas quedan en cero.
 *       Lo mismo si el rollback viene despues, p. ej. porque falla el commit.</li>
 *   <li>Solo se compensa lo que el broker CONFIRMO. Un aviso sin confirmacion a tiempo es ambiguo (puede haberse aplicado o no):
 *       compensarlo a ciegas podria restar horas que nunca se sumaron. Ese caso se deja como ERROR en el log.</li>
 * </ul>
 *
 * <p>No es una transaccion distribuida (no existe una entre un broker y una base): quedan dos ventanas chicas que
 * se documentan, no se esconden: el timeout ambiguo, y que falle la propia compensacion (tambien queda como
 * ERROR, pidiendo correccion manual).</p>
 */
@Component
public class TrainerWorkloadNotifier {

    private static final Logger log = LoggerFactory.getLogger(TrainerWorkloadNotifier.class);

    private final TrainerWorkloadClient client;

    public TrainerWorkloadNotifier(TrainerWorkloadClient client) {
        this.client = client;
    }

    /**
     * Entrega los avisos en orden. Debe llamarse dentro de la transaccion de negocio, DESPUES de los cambios
     * en la base (asi un error de base de datos se detecta antes de tocar al broker).
     *
     * @throws WorkloadServiceException si algun aviso no se pudo confirmar
     */
    public void send(List<WorkloadNotice> notices) {
        if (notices.isEmpty()) {
            return;
        }
        List<WorkloadNotice> delivered = new ArrayList<>();
        boolean inTransaction = TransactionSynchronizationManager.isSynchronizationActive();
        if (inTransaction) {
            // Se registra ANTES de entregar: si el 3er aviso falla, el rollback ya tiene como compensar los 2 primeros.
            TransactionSynchronizationManager.registerSynchronization(new CompensateOnRollback(delivered));
        }
        try {
            for (WorkloadNotice notice : notices) {
                deliver(notice);
                delivered.add(notice);
            }
        } catch (RuntimeException failure) {
            if (!inTransaction) {
                // Sin transaccion no habra rollback que dispare la compensacion: se deshace aca mismo.
                compensate(delivered);
            }
            throw failure;
        }
    }

    private void deliver(WorkloadNotice notice) {
        try {
            client.send(notice);
        } catch (WorkloadTimeoutException unknownOutcome) {
            log.error("RESULTADO DESCONOCIDO: el broker no confirmo el aviso {} de {} ({} min el {}); puede haber "
                            + "quedado en la cola o no. Si el workload del trainer no coincide con sus trainings, revisarlo a mano",
                    notice.action(), notice.trainerUsername(), notice.durationMinutes(), notice.trainingDate());
            throw unknownOutcome;
        }
    }

    /** Deshace los avisos ya confirmados, del ultimo al primero. Nunca lanza: la operacion ya fallo por otro motivo. */
    private void compensate(List<WorkloadNotice> delivered) {
        for (int i = delivered.size() - 1; i >= 0; i--) {
            WorkloadNotice undo = delivered.get(i).inverse();
            try {
                client.send(undo);
                log.warn("Aviso compensado: {} de {} ({} min el {}) para deshacer el {} publicado antes del fallo",
                        undo.action(), undo.trainerUsername(), undo.durationMinutes(), undo.trainingDate(),
                        delivered.get(i).action());
            } catch (RuntimeException failure) {
                log.error("NO SE PUDO COMPENSAR el aviso {} de {} ({} min el {}): el workload de ese trainer queda "
                                + "desfasado y requiere correccion manual ({})", undo.action(), undo.trainerUsername(),
                        undo.durationMinutes(), undo.trainingDate(), failure.getClass().getSimpleName());
            }
        }
    }

    /** Al terminar la transaccion: si hubo rollback, compensa; si el resultado es incierto, lo deja asentado. */
    private final class CompensateOnRollback implements TransactionSynchronization {

        private final List<WorkloadNotice> delivered;

        private CompensateOnRollback(List<WorkloadNotice> delivered) {
            this.delivered = delivered;
        }

        @Override
        public void afterCompletion(int status) {
            if (delivered.isEmpty()) {
                return;
            }
            if (status == STATUS_ROLLED_BACK) {
                compensate(delivered);
            } else if (status == STATUS_UNKNOWN) {
                log.error("El resultado de la transaccion es DESCONOCIDO y ya se publicaron {} aviso(s) en "
                        + "la cola: verificar el workload de los trainers involucrados", delivered.size());
            }
        }
    }
}
