package com.gymcrm.integration.workload;

import com.gymcrm.domain.Training;
import com.gymcrm.domain.User;

import java.time.LocalDate;

/**
 * Un aviso para trainer-workload-service: "a este trainer se le agrego / borro un training de tanta duracion
 * en tal fecha". Es un valor inmutable que se arma ANTES de tocar la base (copia los datos que necesita del
 * training), asi sigue siendo valido aunque la entidad de origen se borre despues y se puede reenviar,
 * invertido, para compensar.
 *
 * @param durationMinutes duracion del training, en minutos (misma unidad que guarda gym-crm y espera el microservicio)
 */
public record WorkloadNotice(String trainerUsername, String trainerFirstName, String trainerLastName,
                             boolean trainerActive, LocalDate trainingDate, int durationMinutes,
                             WorkloadAction action) {

    /** Arma el aviso a partir de un training. Debe llamarse con la entidad todavia accesible (dentro de la transaccion). */
    public static WorkloadNotice of(Training training, WorkloadAction action) {
        User trainer = training.getTrainer().getUser();
        return new WorkloadNotice(trainer.getUsername(), trainer.getFirstName(), trainer.getLastName(),
                trainer.isActive(), training.getTrainingDate(), training.getTrainingDuration(), action);
    }

    /** El mismo aviso con la accion contraria: deshace el efecto de este. */
    public WorkloadNotice inverse() {
        return new WorkloadNotice(trainerUsername, trainerFirstName, trainerLastName, trainerActive, trainingDate,
                durationMinutes, action.inverse());
    }
}
