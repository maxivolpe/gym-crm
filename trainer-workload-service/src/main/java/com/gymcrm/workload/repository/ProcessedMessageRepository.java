package com.gymcrm.workload.repository;

import com.gymcrm.workload.domain.ProcessedMessage;
import org.springframework.data.jpa.repository.JpaRepository;

/** Mensajes ya aplicados, por su id. {@code existsById} y {@code saveAndFlush} vienen de {@link JpaRepository}. */
public interface ProcessedMessageRepository extends JpaRepository<ProcessedMessage, String> {
}
