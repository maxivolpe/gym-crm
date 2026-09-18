package com.gymcrm.mapper;

import com.gymcrm.domain.TrainingType;
import com.gymcrm.dto.trainingtype.TrainingTypeResponse;

public final class TrainingTypeMapper {

    private TrainingTypeMapper() {
    }

    public static TrainingTypeResponse toResponse(TrainingType trainingType) {
        return new TrainingTypeResponse(trainingType.getName(), trainingType.getId());
    }
}
