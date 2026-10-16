package com.gymcrm.integration.workload;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.Training;
import com.gymcrm.domain.TrainingType;
import com.gymcrm.domain.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class WorkloadNoticeTest {

    @Test
    @DisplayName("el aviso copia los datos del trainer y del training al momento de armarlo")
    void of_copiaLosDatos() {
        Trainer trainer = new Trainer(new User("Carlos", "Diaz", "Carlos.Diaz", "hash", false),
                new TrainingType("CARDIO"));
        Trainee trainee = new Trainee(new User("Ana", "Lopez", "Ana.Lopez", "hash", true), LocalDate.of(2000, 1, 1), "x");
        Training training = new Training(trainee, trainer, "Sesion", new TrainingType("CARDIO"),
                LocalDate.of(2026, 10, 16), 75);

        WorkloadNotice notice = WorkloadNotice.of(training, WorkloadAction.ADD);

        assertThat(notice).isEqualTo(new WorkloadNotice("Carlos.Diaz", "Carlos", "Diaz", false,
                LocalDate.of(2026, 10, 16), 75, WorkloadAction.ADD));
    }

    @Test
    @DisplayName("ADD y DELETE son inversas entre si")
    void action_inverse() {
        assertThat(WorkloadAction.ADD.inverse()).isEqualTo(WorkloadAction.DELETE);
        assertThat(WorkloadAction.DELETE.inverse()).isEqualTo(WorkloadAction.ADD);
    }
}
