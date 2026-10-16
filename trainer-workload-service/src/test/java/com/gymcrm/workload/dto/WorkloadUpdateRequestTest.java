package com.gymcrm.workload.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.gymcrm.workload.domain.ActionType;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** El contrato JSON del aviso: como se lee y que campos se exigen. Sin Spring: solo Jackson y Bean Validation. */
class WorkloadUpdateRequestTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();
    private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules();

    private static final String VALID_JSON = """
            {"trainerUsername":"John.Doe","trainerFirstName":"John","trainerLastName":"Doe",
             "isActive":true,"trainingDate":"2026-10-16","trainingDuration":60,"actionType":"ADD"}""";

    @Test
    @DisplayName("un JSON completo se lee con los nombres del contrato y pasa la validacion")
    void jsonValido_seLeeYEsValido() throws Exception {
        WorkloadUpdateRequest request = JSON.readValue(VALID_JSON, WorkloadUpdateRequest.class);

        assertThat(request.trainerUsername()).isEqualTo("John.Doe");
        assertThat(request.trainerFirstName()).isEqualTo("John");
        assertThat(request.trainerLastName()).isEqualTo("Doe");
        assertThat(request.isActive()).isTrue();
        assertThat(request.trainingDate()).isEqualTo(LocalDate.of(2026, 10, 16));
        assertThat(request.trainingDuration()).isEqualTo(60);
        assertThat(request.actionType()).isEqualTo(ActionType.ADD);
        assertThat(VALIDATOR.validate(request)).isEmpty();
    }

    @Test
    @DisplayName("un JSON vacio incumple cada campo obligatorio")
    void jsonVacio_reportaTodosLosCamposObligatorios() throws Exception {
        WorkloadUpdateRequest request = JSON.readValue("{}", WorkloadUpdateRequest.class);

        assertThat(invalidFields(request)).containsExactlyInAnyOrder("trainerUsername", "trainerFirstName",
                "trainerLastName", "isActive", "trainingDate", "trainingDuration", "actionType");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -90})
    @DisplayName("la duracion tiene que ser positiva")
    void duracionNoPositiva_esInvalida(int duration) {
        WorkloadUpdateRequest request = new WorkloadUpdateRequest("John.Doe", "John", "Doe", true,
                LocalDate.of(2026, 10, 16), duration, ActionType.ADD);

        assertThat(invalidFields(request)).containsExactly("trainingDuration");
    }

    @Test
    @DisplayName("un texto en blanco no vale como username")
    void usernameEnBlanco_esInvalido() {
        WorkloadUpdateRequest request = new WorkloadUpdateRequest("   ", "John", "Doe", true,
                LocalDate.of(2026, 10, 16), 60, ActionType.DELETE);

        assertThat(invalidFields(request)).containsExactly("trainerUsername");
    }

    @Test
    @DisplayName("una accion que no es ADD ni DELETE no se puede leer")
    void accionDesconocida_noSeLee() {
        String json = VALID_JSON.replace("\"ADD\"", "\"REMOVE\"");

        assertThatThrownBy(() -> JSON.readValue(json, WorkloadUpdateRequest.class))
                .isInstanceOf(InvalidFormatException.class);
    }

    @Test
    @DisplayName("la duracion tiene tope: un training no dura mas de un dia (1440 min)")
    void duracionMaxima() {
        WorkloadUpdateRequest atTheLimit = new WorkloadUpdateRequest("John.Doe", "John", "Doe", true,
                LocalDate.of(2026, 10, 16), WorkloadUpdateRequest.MAX_DURATION_MINUTES, ActionType.ADD);
        WorkloadUpdateRequest overTheLimit = new WorkloadUpdateRequest("John.Doe", "John", "Doe", true,
                LocalDate.of(2026, 10, 16), WorkloadUpdateRequest.MAX_DURATION_MINUTES + 1, ActionType.ADD);

        assertThat(WorkloadUpdateRequest.MAX_DURATION_MINUTES).isEqualTo(1440);
        assertThat(invalidFields(atTheLimit)).isEmpty();
        assertThat(invalidFields(overTheLimit)).containsExactly("trainingDuration");
    }

    @Test
    @DisplayName("username, nombre y apellido no pueden superar el largo de su columna (255): se rechazan antes de la base")
    void largoMaximoDeTextos() {
        String tooLong = "x".repeat(256);

        assertThat(invalidFields(new WorkloadUpdateRequest(tooLong, "John", "Doe", true, LocalDate.of(2026, 10, 16),
                60, ActionType.ADD))).containsExactly("trainerUsername");
        assertThat(invalidFields(new WorkloadUpdateRequest("John.Doe", tooLong, tooLong, true,
                LocalDate.of(2026, 10, 16), 60, ActionType.ADD)))
                .containsExactlyInAnyOrder("trainerFirstName", "trainerLastName");
        assertThat(invalidFields(new WorkloadUpdateRequest("x".repeat(255), "John", "Doe", true,
                LocalDate.of(2026, 10, 16), 60, ActionType.ADD))).isEmpty();
    }

    private static Set<String> invalidFields(WorkloadUpdateRequest request) {
        return VALIDATOR.validate(request).stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(Object::toString)
                .collect(Collectors.toSet());
    }
}
