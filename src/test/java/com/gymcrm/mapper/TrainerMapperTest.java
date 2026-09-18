package com.gymcrm.mapper;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.domain.User;
import com.gymcrm.dto.trainer.TrainerProfileResponse;
import com.gymcrm.dto.trainer.TrainerUpdateResponse;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrainerMapperTest {

    private Trainer sampleTrainer() {
        Trainer trainer = new Trainer(new User("Carlos", "Diaz", "Carlos.Diaz", "pw", true),
                new TrainingType("FITNESS"));
        Trainee trainee = new Trainee(new User("Ana", "Lopez", "Ana.Lopez", "pw", true),
                LocalDate.of(2000, 1, 1), "x");
        trainer.getTrainees().add(trainee);
        return trainer;
    }

    @Test
    void toProfileResponse_mapeaCamposYTraineesAnidados() {
        TrainerProfileResponse response = TrainerMapper.toProfileResponse(sampleTrainer());

        assertEquals("Carlos", response.firstName());
        assertEquals("Diaz", response.lastName());
        assertEquals("FITNESS", response.specialization());
        assertTrue(response.isActive());
        assertEquals(1, response.traineesList().size());
        assertEquals("Ana.Lopez", response.traineesList().get(0).traineeUsername());
    }

    @Test
    void toUpdateResponse_incluyeElUsername() {
        TrainerUpdateResponse response = TrainerMapper.toUpdateResponse(sampleTrainer());

        assertEquals("Carlos.Diaz", response.username());
        assertEquals(1, response.traineesList().size());
    }

    @Test
    void toSummary_mapeaCamposBasicosMasEspecialidad() {
        var summary = TrainerMapper.toSummary(sampleTrainer());

        assertEquals("Carlos.Diaz", summary.trainerUsername());
        assertEquals("FITNESS", summary.trainerSpecialization());
    }
}
