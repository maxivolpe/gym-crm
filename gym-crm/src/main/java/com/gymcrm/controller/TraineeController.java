package com.gymcrm.controller;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.Training;
import com.gymcrm.domain.User;
import com.gymcrm.dto.common.ActivationRequest;
import com.gymcrm.dto.common.RegistrationResponse;
import com.gymcrm.dto.common.TrainerSummaryResponse;
import com.gymcrm.dto.trainee.TraineeProfileResponse;
import com.gymcrm.dto.trainee.TraineeRegistrationRequest;
import com.gymcrm.dto.trainee.TraineeUpdateRequest;
import com.gymcrm.dto.trainee.TraineeUpdateResponse;
import com.gymcrm.dto.trainee.TrainerRefRequest;
import com.gymcrm.dto.trainee.UpdateTraineeTrainersRequest;
import com.gymcrm.dto.training.TraineeTrainingResponse;
import com.gymcrm.exception.EntityNotFoundException;
import com.gymcrm.mapper.TraineeMapper;
import com.gymcrm.mapper.TrainerMapper;
import com.gymcrm.mapper.TrainingMapper;
import com.gymcrm.security.jwt.IssuedToken;
import com.gymcrm.service.AuthenticationService;
import com.gymcrm.service.Registered;
import com.gymcrm.service.TraineeService;
import com.gymcrm.service.TrainerService;
import com.gymcrm.service.TrainingService;
import com.gymcrm.config.OpenApiConfig;
import com.gymcrm.security.AuthenticatedUser;
import com.gymcrm.security.SelfAccessGuard;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/trainees")
@Tag(name = "Trainees", description = "Alta, perfil, trainers y trainings de un Trainee")
public class TraineeController {

    private final TraineeService traineeService;
    private final TrainerService trainerService;
    private final TrainingService trainingService;
    private final AuthenticationService authenticationService;

    public TraineeController(TraineeService traineeService, TrainerService trainerService,
                              TrainingService trainingService, AuthenticationService authenticationService) {
        this.traineeService = traineeService;
        this.trainerService = trainerService;
        this.trainingService = trainingService;
        this.authenticationService = authenticationService;
    }

    @PostMapping
    @Operation(summary = "Trainee registration",
            description = "Alta de un nuevo Trainee. No requiere autenticacion (Nota 3).")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = ApiDescriptions.CREATED),
            @ApiResponse(responseCode = "400", description = ApiDescriptions.BAD_REQUEST)
    })
    public ResponseEntity<RegistrationResponse> register(@RequestBody @Valid TraineeRegistrationRequest request) {
        Registered<Trainee> registered = traineeService.createTraineeProfile(
                request.firstName(), request.lastName(), request.dateOfBirth(), request.address());
        User user = registered.profile().getUser();
        IssuedToken token = authenticationService.issueToken(user.getUsername());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{username}")
                .buildAndExpand(user.getUsername()).toUri();
        return ResponseEntity.created(location).body(RegistrationResponse.of(user, registered.rawPassword(), token));
    }

    @GetMapping("/{username}")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @Operation(summary = "Get Trainee Profile")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = ApiDescriptions.OK),
            @ApiResponse(responseCode = "401", description = ApiDescriptions.UNAUTHORIZED),
            @ApiResponse(responseCode = "403", description = ApiDescriptions.FORBIDDEN),
            @ApiResponse(responseCode = "404", description = ApiDescriptions.NOT_FOUND)
    })
    public ResponseEntity<TraineeProfileResponse> getProfile(@PathVariable String username,
                                                              @AuthenticationPrincipal AuthenticatedUser caller) {
        SelfAccessGuard.requireSelf(caller, username);
        Trainee trainee = findByUsernameOrThrow(username);
        return ResponseEntity.ok(TraineeMapper.toProfileResponse(trainee));
    }

    @PutMapping("/{username}")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @Operation(summary = "Update Trainee Profile")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = ApiDescriptions.OK),
            @ApiResponse(responseCode = "400", description = ApiDescriptions.BAD_REQUEST),
            @ApiResponse(responseCode = "401", description = ApiDescriptions.UNAUTHORIZED),
            @ApiResponse(responseCode = "403", description = ApiDescriptions.FORBIDDEN),
            @ApiResponse(responseCode = "404", description = ApiDescriptions.NOT_FOUND)
    })
    public ResponseEntity<TraineeUpdateResponse> updateProfile(@PathVariable String username,
                                                                @RequestBody @Valid TraineeUpdateRequest request,
                                                                @AuthenticationPrincipal AuthenticatedUser caller) {
        SelfAccessGuard.requireSelf(caller, username);
        Trainee existing = findByUsernameOrThrow(username);
        Trainee updated = traineeService.updateTraineeProfile(existing.getId(),
                request.firstName(), request.lastName(), request.dateOfBirth(), request.address(), request.isActive());
        return ResponseEntity.ok(TraineeMapper.toUpdateResponse(updated));
    }

    @DeleteMapping("/{username}")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @Operation(summary = "Delete Trainee Profile",
            description = "Hard delete: arrastra en cascada los trainings del trainee (Nota 10). Cada training "
                    + "borrado se descuenta de las horas de su trainer en trainer-workload-service: si algun aviso "
                    + "no se confirma, el borrado se revierte entero.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Perfil y trainings eliminados"),
            @ApiResponse(responseCode = "401", description = ApiDescriptions.UNAUTHORIZED),
            @ApiResponse(responseCode = "403", description = ApiDescriptions.FORBIDDEN),
            @ApiResponse(responseCode = "404", description = ApiDescriptions.NOT_FOUND
                    + ". Tambien lo devuelve un DELETE repetido: al ser hard delete el perfil ya no existe"),
            @ApiResponse(responseCode = "502", description = ApiDescriptions.WORKLOAD_REJECTED),
            @ApiResponse(responseCode = "503", description = ApiDescriptions.WORKLOAD_UNAVAILABLE),
            @ApiResponse(responseCode = "504", description = ApiDescriptions.WORKLOAD_TIMEOUT)
    })
    public ResponseEntity<Void> deleteProfile(@PathVariable String username, @AuthenticationPrincipal AuthenticatedUser caller) {
        SelfAccessGuard.requireSelf(caller, username);
        traineeService.deleteTraineeProfile(username);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/{username}/unassigned-trainers")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @Operation(summary = "Get trainers not assigned to this trainee (active only)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = ApiDescriptions.OK),
            @ApiResponse(responseCode = "401", description = ApiDescriptions.UNAUTHORIZED),
            @ApiResponse(responseCode = "403", description = ApiDescriptions.FORBIDDEN)
    })
    public ResponseEntity<List<TrainerSummaryResponse>> getUnassignedTrainers(
            @PathVariable String username, @AuthenticationPrincipal AuthenticatedUser caller) {
        SelfAccessGuard.requireSelf(caller, username);
        List<Trainer> trainers = trainerService.getUnassignedTrainers(username);
        return ResponseEntity.ok(trainers.stream().map(TrainerMapper::toSummary).toList());
    }

    @PutMapping("/{username}/trainers")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @Operation(summary = "Update Trainee's Trainer List",
            description = "Reemplaza por completo la lista de trainers asignados al trainee.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Lista de trainers resultante (puede ser vacia)"),
            @ApiResponse(responseCode = "400", description = ApiDescriptions.BAD_REQUEST),
            @ApiResponse(responseCode = "401", description = ApiDescriptions.UNAUTHORIZED),
            @ApiResponse(responseCode = "403", description = ApiDescriptions.FORBIDDEN),
            @ApiResponse(responseCode = "404", description = "Algun trainer indicado no existe")
    })
    public ResponseEntity<List<TrainerSummaryResponse>> updateTrainerList(
            @PathVariable String username,
            @RequestBody @Valid UpdateTraineeTrainersRequest request,
            @AuthenticationPrincipal AuthenticatedUser caller) {
        SelfAccessGuard.requireSelf(caller, username);

        List<Long> trainerIds = new ArrayList<>();
        for (TrainerRefRequest ref : request.trainersList()) {
            Trainer trainer = trainerService
                    .getTrainerByUsername(ref.trainerUsername())
                    .orElseThrow(() -> new EntityNotFoundException(
                            "No existe Trainer con username " + ref.trainerUsername()));
            trainerIds.add(trainer.getId());
        }

        List<Trainer> updated = traineeService.updateTraineeTrainers(username, trainerIds);
        return ResponseEntity.ok(updated.stream().map(TrainerMapper::toSummary).toList());
    }

    @GetMapping("/{username}/trainings")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @Operation(summary = "Get Trainee Trainings List")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = ApiDescriptions.OK),
            @ApiResponse(responseCode = "400", description = "Un filtro de fecha no tiene formato ISO (yyyy-MM-dd)"),
            @ApiResponse(responseCode = "401", description = ApiDescriptions.UNAUTHORIZED),
            @ApiResponse(responseCode = "403", description = ApiDescriptions.FORBIDDEN)
    })
    public ResponseEntity<List<TraineeTrainingResponse>> getTrainings(
            @PathVariable String username,
            @Parameter(description = "Filtro opcional: fecha desde")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodFrom,
            @Parameter(description = "Filtro opcional: fecha hasta")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodTo,
            @Parameter(description = "Filtro opcional: nombre del trainer")
            @RequestParam(required = false) String trainerName,
            @Parameter(description = "Filtro opcional: tipo de entrenamiento")
            @RequestParam(required = false) String trainingType,
            @AuthenticationPrincipal AuthenticatedUser caller) {
        SelfAccessGuard.requireSelf(caller, username);
        List<Training> trainings = trainingService.getTraineeTrainings(
                username, periodFrom, periodTo, trainerName, trainingType);
        return ResponseEntity.ok(trainings.stream().map(TrainingMapper::toTraineeTrainingResponse).toList());
    }

    @PatchMapping("/{username}/status")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @Operation(summary = "Activate/De-Activate Trainee",
            description = "No idempotente (Nota 9): pedir el estado en el que ya esta devuelve 409.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Estado actualizado"),
            @ApiResponse(responseCode = "400", description = ApiDescriptions.BAD_REQUEST),
            @ApiResponse(responseCode = "401", description = ApiDescriptions.UNAUTHORIZED),
            @ApiResponse(responseCode = "403", description = ApiDescriptions.FORBIDDEN),
            @ApiResponse(responseCode = "404", description = ApiDescriptions.NOT_FOUND),
            @ApiResponse(responseCode = "409", description = ApiDescriptions.CONFLICT)
    })
    public ResponseEntity<Void> setActive(@PathVariable String username,
                                           @RequestBody @Valid ActivationRequest request,
                                           @AuthenticationPrincipal AuthenticatedUser caller) {
        SelfAccessGuard.requireSelf(caller, username);
        traineeService.setTraineeActive(username, request.isActive());
        return ResponseEntity.ok().build();
    }

    private Trainee findByUsernameOrThrow(String username) {
        return traineeService.getTraineeByUsername(username)
                .orElseThrow(() -> new EntityNotFoundException("No existe Trainee con username " + username));
    }
}
