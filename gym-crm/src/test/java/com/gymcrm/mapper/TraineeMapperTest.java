package com.gymcrm.mapper;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.domain.User;
import com.gymcrm.dto.trainee.TraineeProfileResponse;
import com.gymcrm.dto.trainee.TraineeUpdateResponse;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TraineeMapperTest {

    private Trainee sampleTrainee() {
        Trainee trainee = new Trainee(new User("Ana", "Lopez", "Ana.Lopez", "pw", true),
                LocalDate.of(2000, 1, 1), "Calle Falsa 123");
        Trainer trainer = new Trainer(new User("Carlos", "Diaz", "Carlos.Diaz", "pw", true),
                new TrainingType("FITNESS"));
        trainee.getTrainers().add(trainer);
        return trainee;
    }

    @Test
    void toProfileResponse_mapeaCamposYTrainersAnidados() {
        TraineeProfileResponse response = TraineeMapper.toProfileResponse(sampleTrainee());

        assertEquals("Ana", response.firstName());
        assertEquals("Lopez", response.lastName());
        assertEquals(LocalDate.of(2000, 1, 1), response.dateOfBirth());
        assertEquals("Calle Falsa 123", response.address());
        assertTrue(response.isActive());
        assertEquals(1, response.trainersList().size());
        assertEquals("Carlos.Diaz", response.trainersList().get(0).trainerUsername());
        assertEquals("FITNESS", response.trainersList().get(0).trainerSpecialization());
    }

    @Test
    void toUpdateResponse_incluyeElUsername() {
        TraineeUpdateResponse response = TraineeMapper.toUpdateResponse(sampleTrainee());

        assertEquals("Ana.Lopez", response.username());
        assertEquals(1, response.trainersList().size());
    }

    @Test
    void toSummary_mapeaSoloLosTresCamposBasicos() {
        var summary = TraineeMapper.toSummary(sampleTrainee());

        assertEquals("Ana.Lopez", summary.traineeUsername());
        assertEquals("Ana", summary.traineeFirstName());
        assertEquals("Lopez", summary.traineeLastName());
    }
}
