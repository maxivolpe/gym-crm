package com.gymcrm.controller;

import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.Training;
import com.gymcrm.dto.common.ActivationRequest;
import com.gymcrm.dto.common.RegistrationResponse;
import com.gymcrm.dto.trainer.TrainerProfileResponse;
import com.gymcrm.dto.trainer.TrainerRegistrationRequest;
import com.gymcrm.dto.trainer.TrainerUpdateRequest;
import com.gymcrm.dto.trainer.TrainerUpdateResponse;
import com.gymcrm.dto.training.TrainerTrainingResponse;
import com.gymcrm.exception.EntityNotFoundException;
import com.gymcrm.mapper.TrainerMapper;
import com.gymcrm.mapper.TrainingMapper;
import com.gymcrm.service.TrainerService;
import com.gymcrm.service.TrainingService;
import com.gymcrm.web.security.AuthPrincipal;
import com.gymcrm.web.security.Credentials;
import com.gymcrm.web.security.SelfAccessGuard;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/trainers")
@Tag(name = "Trainers", description = "Alta, perfil y trainings de un Trainer")
public class TrainerController {

    private final TrainerService trainerService;
    private final TrainingService trainingService;

    public TrainerController(TrainerService trainerService, TrainingService trainingService) {
        this.trainerService = trainerService;
        this.trainingService = trainingService;
    }

    @PostMapping
    @Operation(summary = "Trainer registration",
            description = "Alta de un nuevo Trainer. No requiere autenticacion (Nota 3).")
    public ResponseEntity<RegistrationResponse> register(@RequestBody @Valid TrainerRegistrationRequest request) {
        Trainer trainer = trainerService.createTrainerProfile(
                request.firstName(), request.lastName(), request.specialization());
        return ResponseEntity.status(HttpStatus.CREATED).body(RegistrationResponse.from(trainer.getUser()));
    }

    @GetMapping("/{username}")
    @SecurityRequirement(name = "basicAuth")
    @Operation(summary = "Get Trainer Profile")
    public ResponseEntity<TrainerProfileResponse> getProfile(@PathVariable String username,
                                                              @AuthPrincipal Credentials credentials) {
        SelfAccessGuard.requireSelf(credentials, username);
        Trainer trainer = findByUsernameOrThrow(username, credentials);
        return ResponseEntity.ok(TrainerMapper.toProfileResponse(trainer));
    }

    @PutMapping("/{username}")
    @SecurityRequirement(name = "basicAuth")
    @Operation(summary = "Update Trainer Profile",
            description = "La especialidad es de solo lectura: cualquier valor enviado se ignora.")
    public ResponseEntity<TrainerUpdateResponse> updateProfile(@PathVariable String username,
                                                                @RequestBody @Valid TrainerUpdateRequest request,
                                                                @AuthPrincipal Credentials credentials) {
        SelfAccessGuard.requireSelf(credentials, username);
        Trainer existing = findByUsernameOrThrow(username, credentials);
        Trainer updated = trainerService.updateTrainerProfile(username, credentials.password(), existing.getId(),
                request.firstName(), request.lastName(), existing.getSpecialization().getName(), request.isActive());
        return ResponseEntity.ok(TrainerMapper.toUpdateResponse(updated));
    }

    @GetMapping("/{username}/trainings")
    @SecurityRequirement(name = "basicAuth")
    @Operation(summary = "Get Trainer Trainings List")
    public ResponseEntity<List<TrainerTrainingResponse>> getTrainings(
            @PathVariable String username,
            @Parameter(description = "Filtro opcional: fecha desde")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodFrom,
            @Parameter(description = "Filtro opcional: fecha hasta")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodTo,
            @Parameter(description = "Filtro opcional: nombre del trainee")
            @RequestParam(required = false) String traineeName,
            @AuthPrincipal Credentials credentials) {
        SelfAccessGuard.requireSelf(credentials, username);
        List<Training> trainings = trainingService.getTrainerTrainings(
                username, credentials.password(), periodFrom, periodTo, traineeName);
        return ResponseEntity.ok(trainings.stream().map(TrainingMapper::toTrainerTrainingResponse).toList());
    }

    @PatchMapping("/{username}/status")
    @SecurityRequirement(name = "basicAuth")
    @Operation(summary = "Activate/De-Activate Trainer",
            description = "No idempotente (Nota 9): pedir el estado en el que ya esta devuelve 409.")
    public ResponseEntity<Void> setActive(@PathVariable String username,
                                           @RequestBody @Valid ActivationRequest request,
                                           @AuthPrincipal Credentials credentials) {
        SelfAccessGuard.requireSelf(credentials, username);
        trainerService.setTrainerActive(username, credentials.password(), request.isActive());
        return ResponseEntity.ok().build();
    }

    private Trainer findByUsernameOrThrow(String username, Credentials credentials) {
        return trainerService.getTrainerByUsername(username, credentials.password())
                .orElseThrow(() -> new EntityNotFoundException("No existe Trainer con username " + username));
    }
}
