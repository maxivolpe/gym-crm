package com.gymcrm.dto;

import com.gymcrm.dto.trainee.TraineeRegistrationRequest;
import com.gymcrm.dto.trainee.TraineeUpdateRequest;
import com.gymcrm.dto.trainer.TrainerRegistrationRequest;
import com.gymcrm.dto.trainer.TrainerUpdateRequest;
import com.gymcrm.dto.training.TrainingCreateRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Los largos maximos que protegen a la base: un texto mas largo que su columna (255) saldria como un 500, asi
 * que se rechaza antes, con un 400. Prueban cada limite en su borde exacto.
 */
class RequestLimitsTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();
    private static final String NAME_OK = "a".repeat(FieldLimits.NAME_MAX);
    private static final String NAME_TOO_LONG = "a".repeat(FieldLimits.NAME_MAX + 1);
    private static final String TEXT_OK = "a".repeat(FieldLimits.TEXT_MAX);
    private static final String TEXT_TOO_LONG = "a".repeat(FieldLimits.TEXT_MAX + 1);

    private static Set<String> invalidFields(Object request) {
        return VALIDATOR.validate(request).stream().map(ConstraintViolation::getPropertyPath)
                .map(Object::toString).collect(Collectors.toSet());
    }

    @Test
    void elLargoDelNombreDejaElUsernameDentroDeLaColumna() {
        // Nombre.Apellido + sufijo numerico tiene que entrar en los 255 de la columna username.
        assertTrue(FieldLimits.NAME_MAX + 1 + FieldLimits.NAME_MAX + 10 <= 255);
    }

    @Test
    void traineeRegistration_nombreApellidoYDireccion_enSuBordeExacto() {
        assertTrue(invalidFields(new TraineeRegistrationRequest(NAME_OK, NAME_OK, null, TEXT_OK)).isEmpty());
        assertEquals(Set.of("firstName", "lastName", "address"),
                invalidFields(new TraineeRegistrationRequest(NAME_TOO_LONG, NAME_TOO_LONG, null, TEXT_TOO_LONG)));
    }

    @Test
    void traineeUpdate_nombreApellidoYDireccion_enSuBordeExacto() {
        assertTrue(invalidFields(new TraineeUpdateRequest(NAME_OK, NAME_OK, null, TEXT_OK, true)).isEmpty());
        assertEquals(Set.of("firstName", "lastName", "address"),
                invalidFields(new TraineeUpdateRequest(NAME_TOO_LONG, NAME_TOO_LONG, null, TEXT_TOO_LONG, true)));
    }

    @Test
    void trainerRegistrationYUpdate_nombreYApellido_enSuBordeExacto() {
        assertTrue(invalidFields(new TrainerRegistrationRequest(NAME_OK, NAME_OK, "YOGA")).isEmpty());
        assertEquals(Set.of("firstName", "lastName"),
                invalidFields(new TrainerRegistrationRequest(NAME_TOO_LONG, NAME_TOO_LONG, "YOGA")));
        assertTrue(invalidFields(new TrainerUpdateRequest(NAME_OK, NAME_OK, "YOGA", true)).isEmpty());
        assertEquals(Set.of("firstName", "lastName"),
                invalidFields(new TrainerUpdateRequest(NAME_TOO_LONG, NAME_TOO_LONG, "YOGA", true)));
    }

    @Test
    void trainingCreate_nombreYDuracion_enSuBordeExacto() {
        LocalDate date = LocalDate.of(2026, 3, 1);
        assertTrue(invalidFields(new TrainingCreateRequest("a", "b", TEXT_OK, date,
                TrainingCreateRequest.MAX_DURATION_MINUTES)).isEmpty());
        assertEquals(Set.of("trainingName"),
                invalidFields(new TrainingCreateRequest("a", "b", TEXT_TOO_LONG, date, 60)));
        assertEquals(Set.of("trainingDuration"), invalidFields(new TrainingCreateRequest("a", "b", "n", date,
                TrainingCreateRequest.MAX_DURATION_MINUTES + 1)));
        assertEquals(1440, TrainingCreateRequest.MAX_DURATION_MINUTES);
    }
}
