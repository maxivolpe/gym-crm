package com.gymcrm.integration.workload;

import com.gymcrm.web.logging.TransactionIdFilter;
import jakarta.jms.JMSSecurityException;
import jakarta.jms.ResourceAllocationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.jms.JmsException;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.jms.support.converter.MessageConversionException;

/**
 * Publica los avisos en la cola de ActiveMQ de la que lee trainer-workload-service. Todo el trato con JMS (conexion,
 * sesion, productor, conversion a JSON) lo hace el {@link JmsTemplate} de Spring: este cliente solo dice QUE enviar y
 * traduce las fallas.
 *
 * <p><b>Envio sincronico y persistente</b>: el aviso es un mensaje PERSISTENT, y el broker confirma (ack) que lo guardo
 * en disco antes de que {@link #send} vuelva. Esa confirmacion es la que permite la semantica estricta de gym-crm: si
 * el broker no la da, la excepcion sale, la transaccion de negocio se revierte y el cliente de la API recibe el error.
 * Lo que ya NO existe es esperar a que trainer-workload-service lo procese: eso ocurre despues, por su cuenta, y puede
 * hacerlo recien cuando este disponible.</p>
 *
 * <p><b>Orden por trainer</b>: cada mensaje lleva {@code JMSXGroupID = username del trainer}. ActiveMQ entrega todos los
 * mensajes de un mismo grupo al MISMO consumidor y en orden, aunque haya varias instancias del servicio leyendo de la
 * cola. Sin esto, con dos consumidores el DELETE que compensa un ADD podria procesarse antes que el ADD, y las horas
 * quedarian mal.</p>
 *
 * <p><b>Que se sabe del resultado</b> (lo que decide si se puede compensar) depende de HASTA DONDE llego el envio, no
 * del tipo de excepcion: si fallo antes de armar el mensaje (no hubo conexion, sesion o productor) el aviso no salio
 * ({@link WorkloadUnavailableException}); si el broker rechazo las credenciales, lo rechazo ({@link WorkloadRejectedException});
 * si fallo YA enviando (no llego la confirmacion a tiempo, se corto la conexion) es ambiguo
 * ({@link WorkloadTimeoutException}): el aviso pudo haber quedado en la cola o no. No hay reintentos automaticos por la
 * misma razon que antes: reenviar un aviso que si llego lo contaria dos veces.</p>
 */
public class JmsTrainerWorkloadClient implements TrainerWorkloadClient {

    /** Propiedad JMS estandar que ActiveMQ usa para agrupar mensajes ("message groups"). */
    static final String GROUP_ID_PROPERTY = "JMSXGroupID";

    /** Propiedad con el id de la transaccion del request que origino el aviso, para seguirlo en los logs del consumidor. */
    static final String TRANSACTION_ID_PROPERTY = "transactionId";

    private static final Logger log = LoggerFactory.getLogger(JmsTrainerWorkloadClient.class);

    private final JmsTemplate jmsTemplate;
    private final String queue;

    public JmsTrainerWorkloadClient(JmsTemplate jmsTemplate, String queue) {
        this.jmsTemplate = jmsTemplate;
        this.queue = queue;
    }

    @Override
    public void send(WorkloadNotice notice) {
        String transactionId = MDC.get(TransactionIdFilter.TRANSACTION_ID_MDC_KEY);
        // JmsTemplate llama a este post-procesador cuando YA tiene conexion, sesion y productor y esta por enviar:
        // si algo falla y la marca sigue en false, el aviso seguro no salio.
        boolean[] reachedSend = {false};
        try {
            jmsTemplate.convertAndSend(queue, WorkloadMessage.from(notice), message -> {
                reachedSend[0] = true;
                message.setStringProperty(GROUP_ID_PROPERTY, notice.trainerUsername());
                if (transactionId != null) {
                    message.setStringProperty(TRANSACTION_ID_PROPERTY, transactionId);
                }
                return message;
            });
        } catch (JmsException failure) {
            throw translate(failure, reachedSend[0]);
        }
        log.info("Aviso publicado en la cola {}: {} de {} ({} min el {})", queue, notice.action(),
                notice.trainerUsername(), notice.durationMinutes(), notice.trainingDate());
    }

    /**
     * Convierte una falla de JMS en la que corresponde segun lo que se sabe del aviso.
     *
     * @param reachedSend si el envio llego a empezar (habia conexion, sesion y productor). Si no, el aviso no salio
     *                    sin importar el tipo de la excepcion: no se conecto, el broker no contesto a tiempo, etc.
     */
    static WorkloadServiceException translate(JmsException failure, boolean reachedSend) {
        if (failure instanceof MessageConversionException) {
            return new WorkloadRejectedException("No se pudo convertir el aviso a JSON: no se envio", failure);
        }
        if (causedBy(failure, JMSSecurityException.class)) {
            return new WorkloadRejectedException("El broker rechazo las credenciales de gym-crm", failure);
        }
        if (!reachedSend || causedBy(failure, ResourceAllocationException.class)) {
            return new WorkloadUnavailableException("No se pudo conectar con el broker de mensajeria o este no tiene "
                    + "recursos: el aviso no se publico", failure);
        }
        return new WorkloadTimeoutException("El broker no confirmo el aviso (sin respuesta a tiempo o conexion cortada): "
                + "no se sabe si quedo en la cola", failure);
    }

    @SafeVarargs
    private static boolean causedBy(Throwable error, Class<? extends Throwable>... types) {
        for (Throwable current = error; current != null; current = current.getCause()) {
            for (Class<? extends Throwable> type : types) {
                if (type.isInstance(current)) {
                    return true;
                }
            }
            if (current.getCause() == current) {
                break;
            }
        }
        return false;
    }
}
