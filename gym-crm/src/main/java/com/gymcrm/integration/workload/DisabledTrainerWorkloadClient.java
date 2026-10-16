package com.gymcrm.integration.workload;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Reemplazo cuando la integracion esta apagada ({@code gymcrm.integration.workload.enabled=false}): gym-crm
 * corre solo, las horas no se registran y las operaciones no dependen del microservicio.
 */
@Component
@ConditionalOnProperty(prefix = "gymcrm.integration.workload", name = "enabled", havingValue = "false")
public class DisabledTrainerWorkloadClient implements TrainerWorkloadClient {

    private static final Logger log = LoggerFactory.getLogger(DisabledTrainerWorkloadClient.class);

    @Override
    public void send(WorkloadNotice notice) {
        log.debug("Integracion con trainer-workload-service deshabilitada: aviso omitido ({} de {})",
                notice.action(), notice.trainerUsername());
    }
}
