package com.gymcrm.controller;

import com.gymcrm.domain.Trainer;
import com.gymcrm.domain.Training;
import com.gymcrm.domain.User;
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
import com.gymcrm.security.jwt.IssuedToken;
import com.gymcrm.service.AuthenticationService;
import com.gymcrm.service.Registered;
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
import java.util.List;

@RestController
@RequestMapping("/api/trainers")
@Tag(name = "Trainers", description = "Alta, perfil y trainings de un Trainer")
public class TrainerController {

    private final TrainerService trainerService;
    private final TrainingService trainingService;
    private final AuthenticationService authenticationService;

    public TrainerController(TrainerService trainerService, TrainingService trainingService,
                              AuthenticationService authenticationService) {
        this.trainerService = trainerService;
        this.trainingService = trainingService;
        this.authenticationService = authenticationService;
    }

    @PostMapping
    @Operation(summary = "Trainer registration",
            description = "Alta de un nuevo Trainer. No requiere autenticacion (Nota 3).")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = ApiDescriptions.CREATED),
            @ApiResponse(responseCode = "400", description = ApiDescriptions.BAD_REQUEST),
            @ApiResponse(responseCode = "404", description = "La especialidad indicada no existe en el catalogo")
    })
    public ResponseEntity<RegistrationResponse> register(@RequestBody @Valid TrainerRegistrationRequest request) {
        Registered<Trainer> registered = trainerService.createTrainerProfile(
                request.firstName(), request.lastName(), request.specialization());
        User user = registered.profile().getUser();
        IssuedToken token = authenticationService.issueToken(user.getUsername());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{username}")
                .buildAndExpand(user.getUsername()).toUri();
        return ResponseEntity.created(location).body(RegistrationResponse.of(user, registered.rawPassword(), token));
    }

    @GetMapping("/{username}")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @Operation(summary = "Get Trainer Profile")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = ApiDescriptions.OK),
            @ApiResponse(responseCode = "401", description = ApiDescriptions.UNAUTHORIZED),
            @ApiResponse(responseCode = "403", description = ApiDescriptions.FORBIDDEN),
            @ApiResponse(responseCode = "404", description = ApiDescriptions.NOT_FOUND)
    })
    public ResponseEntity<TrainerProfileResponse> getProfile(@PathVariable String username,
                                                              @AuthenticationPrincipal AuthenticatedUser caller) {
        SelfAccessGuard.requireSelf(caller, username);
        Trainer trainer = findByUsernameOrThrow(username);
        return ResponseEntity.ok(TrainerMapper.toProfileResponse(trainer));
    }

    @PutMapping("/{username}")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @Operation(summary = "Update Trainer Profile",
            description = "La especialidad es de solo lectura: cualquier valor enviado se ignora.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = ApiDescriptions.OK),
            @ApiResponse(responseCode = "400", description = ApiDescriptions.BAD_REQUEST),
            @ApiResponse(responseCode = "401", description = ApiDescriptions.UNAUTHORIZED),
            @ApiResponse(responseCode = "403", description = ApiDescriptions.FORBIDDEN),
            @ApiResponse(responseCode = "404", description = ApiDescriptions.NOT_FOUND)
    })
    public ResponseEntity<TrainerUpdateResponse> updateProfile(@PathVariable String username,
                                                                @RequestBody @Valid TrainerUpdateRequest request,
                                                                @AuthenticationPrincipal AuthenticatedUser caller) {
        SelfAccessGuard.requireSelf(caller, username);
        Trainer existing = findByUsernameOrThrow(username);
        Trainer updated = trainerService.updateTrainerProfile(existing.getId(),
                request.firstName(), request.lastName(), existing.getSpecialization().getName(), request.isActive());
        return ResponseEntity.ok(TrainerMapper.toUpdateResponse(updated));
    }

    @GetMapping("/{username}/trainings")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @Operation(summary = "Get Trainer Trainings List")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = ApiDescriptions.OK),
            @ApiResponse(responseCode = "400", description = "Un filtro de fecha no tiene formato ISO (yyyy-MM-dd)"),
            @ApiResponse(responseCode = "401", description = ApiDescriptions.UNAUTHORIZED),
            @ApiResponse(responseCode = "403", description = ApiDescriptions.FORBIDDEN)
    })
    public ResponseEntity<List<TrainerTrainingResponse>> getTrainings(
            @PathVariable String username,
            @Parameter(description = "Filtro opcional: fecha desde")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodFrom,
            @Parameter(description = "Filtro opcional: fecha hasta")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodTo,
            @Parameter(description = "Filtro opcional: nombre del trainee")
            @RequestParam(required = false) String traineeName,
            @AuthenticationPrincipal AuthenticatedUser caller) {
        SelfAccessGuard.requireSelf(caller, username);
        List<Training> trainings = trainingService.getTrainerTrainings(
                username, periodFrom, periodTo, traineeName);
        return ResponseEntity.ok(trainings.stream().map(TrainingMapper::toTrainerTrainingResponse).toList());
    }

    @PatchMapping("/{username}/status")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @Operation(summary = "Activate/De-Activate Trainer",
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
        trainerService.setTrainerActive(username, request.isActive());
        return ResponseEntity.ok().build();
    }

    private Trainer findByUsernameOrThrow(String username) {
        return trainerService.getTrainerByUsername(username)
                .orElseThrow(() -> new EntityNotFoundException("No existe Trainer con username " + username));
    }
}
