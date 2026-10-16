package com.gymcrm.dto;

import com.gymcrm.dto.trainee.TrainerRefRequest;
import com.gymcrm.dto.trainee.UpdateTraineeTrainersRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Regresion de un 500 real: un elemento nulo en la lista llegaba al controller y lanzaba NullPointerException. */
class UpdateTraineeTrainersRequestTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void unaListaConUnElementoNulo_esInvalida_yNoLlegaAlControlador() {
        List<TrainerRefRequest> withNull = new ArrayList<>();
        withNull.add(null);

        Set<ConstraintViolation<UpdateTraineeTrainersRequest>> violations =
                VALIDATOR.validate(new UpdateTraineeTrainersRequest(withNull));

        assertFalse(violations.isEmpty());
        assertTrue(violations.iterator().next().getPropertyPath().toString().startsWith("trainersList"));
    }

    @Test
    void unElementoSinUsername_sigueSiendoInvalido() {
        assertEquals(1, VALIDATOR.validate(
                new UpdateTraineeTrainersRequest(List.of(new TrainerRefRequest("  ")))).size());
    }

    @Test
    void laListaVacia_sigueSiendoValida_esLaFormaDeDesasignarATodos() {
        assertTrue(VALIDATOR.validate(new UpdateTraineeTrainersRequest(List.of())).isEmpty());
    }

    @Test
    void laListaNula_esInvalida() {
        assertFalse(VALIDATOR.validate(new UpdateTraineeTrainersRequest(null)).isEmpty());
    }

    @Test
    void unaListaConTrainersValidos_esValida() {
        assertTrue(VALIDATOR.validate(new UpdateTraineeTrainersRequest(
                List.of(new TrainerRefRequest("Carlos.Diaz"), new TrainerRefRequest("Marta.Gil")))).isEmpty());
    }
}
