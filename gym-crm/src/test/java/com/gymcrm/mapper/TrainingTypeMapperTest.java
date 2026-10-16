package com.gymcrm.mapper;

import com.gymcrm.domain.TrainingType;
import com.gymcrm.dto.trainingtype.TrainingTypeResponse;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TrainingTypeMapperTest {

    @Test
    void toResponse_mapeaNombreEId() {
        TrainingType type = new TrainingType("YOGA");

        TrainingTypeResponse response = TrainingTypeMapper.toResponse(type);

        assertEquals("YOGA", response.trainingType());
        assertEquals(type.getId(), response.trainingTypeId());
    }
}
