package com.gymcrm.workload.messaging;

import com.gymcrm.workload.service.TrainerTrainingSummaryService;
import com.gymcrm.workload.web.logging.TransactionIdFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.jms.annotation.JmsListener;
import org.springframework.jms.support.JmsHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;

/**
 * Consume los avisos que publica gym-crm. Es lo que reemplaza al {@code POST /api/trainer-workloads}: en vez de que
 * gym-crm espere la respuesta, deja el aviso en la cola y este servicio lo procesa cuando puede.
 *
 * <p><b>Que pasa con cada mensaje:</b></p>
 * <ul>
 *   <li><b>Valido</b>: se aplica a las horas del trainer, una sola vez aunque el broker lo reentregue (ver
 *       {@link TrainerTrainingSummaryService#updateWorkload(com.gymcrm.workload.dto.WorkloadUpdateRequest, String)}).</li>
 *   <li><b>Invalido</b> (JSON roto, sin tipo, informacion requerida ausente): reintentarlo no lo arregla, asi que va
 *       directo a la cola de mensajes muertos y se confirma el original. No se pierde ni traba la cola.</li>
 *   <li><b>Falla pasajera al aplicarlo</b> (p. ej. la base no responde): la excepcion sale, la sesion hace rollback y
 *       el broker lo reentrega con espera creciente; agotados los reintentos, el broker lo manda a la misma DLQ.</li>
 * </ul>
 *
 * <p>El {@code transactionId} que gym-crm puso en el mensaje se adopta en el MDC mientras se procesa, asi los logs de
 * las dos aplicaciones se siguen con un solo {@code grep}, igual que antes con el header HTTP.</p>
 */
public class WorkloadMessageListener {

    private static final Logger log = LoggerFactory.getLogger(WorkloadMessageListener.class);

    private final TrainerTrainingSummaryService service;
    private final DeadLetterPublisher deadLetters;

    public WorkloadMessageListener(TrainerTrainingSummaryService service, DeadLetterPublisher deadLetters) {
        this.service = service;
        this.deadLetters = deadLetters;
    }

    @JmsListener(destination = "${gymcrm.workload.messaging.queue:trainer-workload.updates}",
            containerFactory = WorkloadMessagingConfig.LISTENER_FACTORY)
    public void onMessage(@Payload InboundWorkloadMessage message,
                          @Header(JmsHeaders.MESSAGE_ID) String messageId,
                          @Header(name = TransactionIdFilter.TRANSACTION_ID_MDC_KEY, required = false)
                          String transactionId) {
        MDC.put(TransactionIdFilter.TRANSACTION_ID_MDC_KEY, TransactionIdFilter.adoptOrGenerate(transactionId));
        try {
            switch (message) {
                case InboundWorkloadMessage.Valid valid -> {
                    log.info("Aviso recibido: {} de {} ({} min el {})", valid.request().actionType(),
                            valid.request().trainerUsername(), valid.request().trainingDuration(),
                            valid.request().trainingDate());
                    service.updateWorkload(valid.request(), messageId);
                }
                case InboundWorkloadMessage.Invalid invalid -> deadLetters.publish(invalid, messageId);
            }
        } finally {
            MDC.remove(TransactionIdFilter.TRANSACTION_ID_MDC_KEY);
        }
    }
}
