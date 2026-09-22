package com.gymcrm.controller;

import com.gymcrm.domain.Trainee;
import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.Training;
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
import com.gymcrm.service.TraineeService;
import com.gymcrm.service.TrainerService;
import com.gymcrm.service.TrainingService;
import com.gymcrm.web.security.AuthPrincipal;
import com.gymcrm.web.security.Credentials;
import com.gymcrm.web.security.SelfAccessGuard;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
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

    public TraineeController(TraineeService traineeService, TrainerService trainerService,
                              TrainingService trainingService) {
        this.traineeService = traineeService;
        this.trainerService = trainerService;
        this.trainingService = trainingService;
    }

    @PostMapping
    @Operation(summary = "Trainee registration",
            description = "Alta de un nuevo Trainee. No requiere autenticacion (Nota 3).")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = ApiDescriptions.CREATED),
            @ApiResponse(responseCode = "400", description = ApiDescriptions.BAD_REQUEST)
    })
    public ResponseEntity<RegistrationResponse> register(@RequestBody @Valid TraineeRegistrationRequest request) {
        Trainee trainee = traineeService.createTraineeProfile(
                request.firstName(), request.lastName(), request.dateOfBirth(), request.address());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{username}")
                .buildAndExpand(trainee.getUser().getUsername()).toUri();
        return ResponseEntity.created(location).body(RegistrationResponse.from(trainee.getUser()));
    }

    @GetMapping("/{username}")
    @SecurityRequirement(name = "basicAuth")
    @Operation(summary = "Get Trainee Profile")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = ApiDescriptions.OK),
            @ApiResponse(responseCode = "401", description = ApiDescriptions.UNAUTHORIZED),
            @ApiResponse(responseCode = "403", description = ApiDescriptions.FORBIDDEN),
            @ApiResponse(responseCode = "404", description = ApiDescriptions.NOT_FOUND)
    })
    public ResponseEntity<TraineeProfileResponse> getProfile(@PathVariable String username,
                                                              @AuthPrincipal Credentials credentials) {
        SelfAccessGuard.requireSelf(credentials, username);
        Trainee trainee = findByUsernameOrThrow(username, credentials);
        return ResponseEntity.ok(TraineeMapper.toProfileResponse(trainee));
    }

    @PutMapping("/{username}")
    @SecurityRequirement(name = "basicAuth")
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
                                                                @AuthPrincipal Credentials credentials) {
        SelfAccessGuard.requireSelf(credentials, username);
        Trainee existing = findByUsernameOrThrow(username, credentials);
        Trainee updated = traineeService.updateTraineeProfile(username, credentials.password(), existing.getId(),
                request.firstName(), request.lastName(), request.dateOfBirth(), request.address(), request.isActive());
        return ResponseEntity.ok(TraineeMapper.toUpdateResponse(updated));
    }

    @DeleteMapping("/{username}")
    @SecurityRequirement(name = "basicAuth")
    @Operation(summary = "Delete Trainee Profile",
            description = "Hard delete: arrastra en cascada los trainings del trainee (Nota 10).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Perfil y trainings eliminados"),
            @ApiResponse(responseCode = "401", description = ApiDescriptions.UNAUTHORIZED
                    + ". Tambien lo devuelve un DELETE repetido: al ser hard delete la cuenta ya no existe "
                    + "y sus credenciales dejan de valer"),
            @ApiResponse(responseCode = "403", description = ApiDescriptions.FORBIDDEN),
            @ApiResponse(responseCode = "404", description = ApiDescriptions.NOT_FOUND)
    })
    public ResponseEntity<Void> deleteProfile(@PathVariable String username, @AuthPrincipal Credentials credentials) {
        SelfAccessGuard.requireSelf(credentials, username);
        traineeService.deleteTraineeProfile(username, credentials.password());
        return ResponseEntity.ok().build();
    }

    @GetMapping("/{username}/unassigned-trainers")
    @SecurityRequirement(name = "basicAuth")
    @Operation(summary = "Get trainers not assigned to this trainee (active only)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = ApiDescriptions.OK),
            @ApiResponse(responseCode = "401", description = ApiDescriptions.UNAUTHORIZED),
            @ApiResponse(responseCode = "403", description = ApiDescriptions.FORBIDDEN)
    })
    public ResponseEntity<List<TrainerSummaryResponse>> getUnassignedTrainers(
            @PathVariable String username, @AuthPrincipal Credentials credentials) {
        SelfAccessGuard.requireSelf(credentials, username);
        List<Trainer> trainers = trainerService.getUnassignedTrainers(username, credentials.password());
        return ResponseEntity.ok(trainers.stream().map(TrainerMapper::toSummary).toList());
    }

    @PutMapping("/{username}/trainers")
    @SecurityRequirement(name = "basicAuth")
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
            @AuthPrincipal Credentials credentials) {
        SelfAccessGuard.requireSelf(credentials, username);

        List<Long> trainerIds = new ArrayList<>();
        for (TrainerRefRequest ref : request.trainersList()) {
            Trainer trainer = trainerService
                    .findByUsername(credentials.username(), credentials.password(), ref.trainerUsername())
                    .orElseThrow(() -> new EntityNotFoundException(
                            "No existe Trainer con username " + ref.trainerUsername()));
            trainerIds.add(trainer.getId());
        }

        List<Trainer> updated = traineeService.updateTraineeTrainers(username, credentials.password(), trainerIds);
        return ResponseEntity.ok(updated.stream().map(TrainerMapper::toSummary).toList());
    }

    @GetMapping("/{username}/trainings")
    @SecurityRequirement(name = "basicAuth")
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
            @AuthPrincipal Credentials credentials) {
        SelfAccessGuard.requireSelf(credentials, username);
        List<Training> trainings = trainingService.getTraineeTrainings(
                username, credentials.password(), periodFrom, periodTo, trainerName, trainingType);
        return ResponseEntity.ok(trainings.stream().map(TrainingMapper::toTraineeTrainingResponse).toList());
    }

    @PatchMapping("/{username}/status")
    @SecurityRequirement(name = "basicAuth")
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
                                           @AuthPrincipal Credentials credentials) {
        SelfAccessGuard.requireSelf(credentials, username);
        traineeService.setTraineeActive(username, credentials.password(), request.isActive());
        return ResponseEntity.ok().build();
    }

    private Trainee findByUsernameOrThrow(String username, Credentials credentials) {
        return traineeService.getTraineeByUsername(username, credentials.password())
                .orElseThrow(() -> new EntityNotFoundException("No existe Trainee con username " + username));
    }
}
