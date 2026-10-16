package com.gymcrm.controller;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.dto.training.TrainingCreateRequest;
import com.gymcrm.exception.EntityNotFoundException;
import com.gymcrm.service.TraineeService;
import com.gymcrm.service.TrainerService;
import com.gymcrm.service.TrainingService;
import com.gymcrm.config.OpenApiConfig;
import com.gymcrm.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoint 14 (Add Training). Sin update/delete via REST (Nota 6): esta es la unica escritura
 * sobre trainings. Un training lo agenda una de las dos personas que participan de el: quien
 * llama (autenticado con el token Bearer, Nota 3) tiene que ser el trainee o el
 * trainer indicados; la regla vive en {@code TrainingService.createTraining} y devuelve 403 si no.
 * No usa {@link com.gymcrm.security.SelfAccessGuard} porque ahi la parte "propia" puede ser
 * cualquiera de las dos.
 */
@RestController
@RequestMapping("/api/trainings")
@Tag(name = "Trainings", description = "Alta de trainings")
public class TrainingController {

    private final TrainingService trainingService;
    private final TraineeService traineeService;
    private final TrainerService trainerService;

    public TrainingController(TrainingService trainingService, TraineeService traineeService,
                               TrainerService trainerService) {
        this.trainingService = trainingService;
        this.traineeService = traineeService;
        this.trainerService = trainerService;
    }

    @PostMapping
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @Operation(summary = "Add Training",
            description = "Solo el trainee o el trainer del training pueden agendarlo. El tipo de "
                    + "entrenamiento se toma de la especialidad del trainer. Cada training agendado se suma a las "
                    + "horas del trainer en trainer-workload-service: si ese aviso no se confirma, el training NO se crea.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Training creado"),
            @ApiResponse(responseCode = "400", description = ApiDescriptions.BAD_REQUEST),
            @ApiResponse(responseCode = "401", description = ApiDescriptions.UNAUTHORIZED),
            @ApiResponse(responseCode = "403", description = "El usuario autenticado no es ni el trainee ni el trainer del training"),
            @ApiResponse(responseCode = "404", description = "El trainee o el trainer indicado no existe"),
            @ApiResponse(responseCode = "502", description = ApiDescriptions.WORKLOAD_REJECTED),
            @ApiResponse(responseCode = "503", description = ApiDescriptions.WORKLOAD_UNAVAILABLE),
            @ApiResponse(responseCode = "504", description = ApiDescriptions.WORKLOAD_TIMEOUT)
    })
    public ResponseEntity<Void> addTraining(@RequestBody @Valid TrainingCreateRequest request,
                                             @AuthenticationPrincipal AuthenticatedUser caller) {
        Trainee trainee = traineeService
                .getTraineeByUsername(request.traineeUsername())
                .orElseThrow(() -> new EntityNotFoundException(
                        "No existe Trainee con username " + request.traineeUsername()));
        Trainer trainer = trainerService
                .getTrainerByUsername(request.trainerUsername())
                .orElseThrow(() -> new EntityNotFoundException(
                        "No existe Trainer con username " + request.trainerUsername()));

        trainingService.createTraining(caller.username(), trainee.getId(), trainer.getId(),
                request.trainingName(), trainer.getSpecialization().getName(), request.trainingDate(),
                request.trainingDuration());
        return ResponseEntity.ok().build();
    }
}
