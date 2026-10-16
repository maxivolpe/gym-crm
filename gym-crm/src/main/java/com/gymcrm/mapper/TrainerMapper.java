package com.gymcrm.mapper;

import com.gymcrm.domain.Trainer;
import com.gymcrm.dto.common.TraineeSummaryResponse;
import com.gymcrm.dto.common.TrainerSummaryResponse;
import com.gymcrm.dto.trainer.TrainerProfileResponse;
import com.gymcrm.dto.trainer.TrainerUpdateResponse;

import java.util.List;

/** Entidad {@link Trainer} -> DTOs de respuesta. Metodos estaticos, mismo criterio que
 *  {@link TraineeMapper}. */
public final class TrainerMapper {

    private TrainerMapper() {
    }

    public static TrainerProfileResponse toProfileResponse(Trainer trainer) {
        return new TrainerProfileResponse(
                trainer.getUser().getFirstName(),
                trainer.getUser().getLastName(),
                trainer.getSpecialization().getName(),
                trainer.getUser().isActive(),
                toTraineeSummaries(trainer));
    }

    public static TrainerUpdateResponse toUpdateResponse(Trainer trainer) {
        return new TrainerUpdateResponse(
                trainer.getUser().getUsername(),
                trainer.getUser().getFirstName(),
                trainer.getUser().getLastName(),
                trainer.getSpecialization().getName(),
                trainer.getUser().isActive(),
                toTraineeSummaries(trainer));
    }

    public static TrainerSummaryResponse toSummary(Trainer trainer) {
        return new TrainerSummaryResponse(
                trainer.getUser().getUsername(),
                trainer.getUser().getFirstName(),
                trainer.getUser().getLastName(),
                trainer.getSpecialization().getName());
    }

    private static List<TraineeSummaryResponse> toTraineeSummaries(Trainer trainer) {
        return trainer.getTrainees().stream().map(TraineeMapper::toSummary).toList();
    }
}
