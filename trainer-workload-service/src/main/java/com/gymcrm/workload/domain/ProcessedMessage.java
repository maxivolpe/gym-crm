package com.gymcrm.workload.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

import java.time.Instant;

/**
 * Marca de un mensaje ya aplicado (tabla {@code processed_messages}): su {@code JMSMessageID}.
 *
 * <p>Existe porque ActiveMQ entrega <b>al menos una vez</b>: si el servicio aplica un aviso a la base pero falla
 * antes de confirmarle al broker (se cae, se corta la conexion), el broker lo reentrega, y sin esta marca las horas
 * se sumarian dos veces. La marca se guarda en la MISMA transaccion que el cambio de horas: o se aplican las dos
 * cosas o ninguna, asi que "tiene marca" significa exactamente "ya se aplico".</p>
 *
 * <p>Implementa {@link Persistable} por el mismo motivo que {@link TrainerWorkload}: el id lo asigna la aplicacion,
 * y sin eso Spring Data usaria {@code merge}, que no falla si otro hilo ya guardo la misma marca.</p>
 */
@Entity
@Table(name = "processed_messages")
public class ProcessedMessage implements Persistable<String> {

    @Id
    @Column(name = "message_id", nullable = false, updatable = false)
    private String messageId;

    @Column(name = "processed_at", nullable = false, updatable = false)
    private Instant processedAt;

    @Transient
    private boolean newEntity = true;

    /** Requerido por JPA. */
    protected ProcessedMessage() {
    }

    public ProcessedMessage(String messageId, Instant processedAt) {
        if (messageId == null || messageId.isBlank()) {
            throw new IllegalArgumentException("messageId no puede estar vacio");
        }
        this.messageId = messageId;
        this.processedAt = processedAt;
    }

    @Override
    public String getId() {
        return messageId;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }

    @Override
    public boolean isNew() {
        return newEntity;
    }

    /** Despues de guardarse o de cargarse de la base, el objeto deja de ser "nuevo". */
    @PostPersist
    @PostLoad
    void markNotNew() {
        this.newEntity = false;
    }
}
