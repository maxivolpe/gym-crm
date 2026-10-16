package com.gymcrm.mapper;

import com.gymcrm.domain.Trainee;
import com.gymcrm.dto.common.TraineeSummaryResponse;
import com.gymcrm.dto.common.TrainerSummaryResponse;
import com.gymcrm.dto.trainee.TraineeProfileResponse;
import com.gymcrm.dto.trainee.TraineeUpdateResponse;

import java.util.List;

/** Entidad {@link Trainee} -> DTOs de respuesta. Metodos estaticos: sin estado, mismo criterio
 *  que {@link com.gymcrm.util.Validations}. */
public final class TraineeMapper {

    private TraineeMapper() {
    }

    public static TraineeProfileResponse toProfileResponse(Trainee trainee) {
        return new TraineeProfileResponse(
                trainee.getUser().getFirstName(),
                trainee.getUser().getLastName(),
                trainee.getDateOfBirth(),
                trainee.getAddress(),
                trainee.getUser().isActive(),
                toTrainerSummaries(trainee));
    }

    public static TraineeUpdateResponse toUpdateResponse(Trainee trainee) {
        return new TraineeUpdateResponse(
                trainee.getUser().getUsername(),
                trainee.getUser().getFirstName(),
                trainee.getUser().getLastName(),
                trainee.getDateOfBirth(),
                trainee.getAddress(),
                trainee.getUser().isActive(),
                toTrainerSummaries(trainee));
    }

    public static TraineeSummaryResponse toSummary(Trainee trainee) {
        return new TraineeSummaryResponse(
                trainee.getUser().getUsername(),
                trainee.getUser().getFirstName(),
                trainee.getUser().getLastName());
    }

    private static List<TrainerSummaryResponse> toTrainerSummaries(Trainee trainee) {
        return trainee.getTrainers().stream().map(TrainerMapper::toSummary).toList();
    }
}
