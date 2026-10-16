package com.gymcrm.workload.controller;

import com.gymcrm.workload.config.OpenApiConfig;
import com.gymcrm.workload.dto.MonthlyWorkloadResponse;
import com.gymcrm.workload.dto.TrainerWorkloadResponse;
import com.gymcrm.workload.dto.WorkloadUpdateRequest;
import com.gymcrm.workload.service.TrainerWorkloadService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * API REST del microservicio (nivel 2 de Richardson: recursos con sustantivos en plural y el verbo
 * HTTP correcto con su codigo de estado). El recurso es "el workload de un trainer".
 *
 * <p>El aviso de gym-crm es un {@code POST} sobre la coleccion y no un {@code PUT}/{@code DELETE}
 * sobre el trainer: el contrato fijado por el enunciado manda en un mismo cuerpo el trainer, el
 * training y la accion (ADD/DELETE), y ese aviso es un hecho nuevo que se registra, no el estado final
 * de un recurso.</p>
 */
@RestController
@RequestMapping("/api/trainer-workloads")
@Tag(name = "Trainer workload", description = "Horas de entrenamiento de cada trainer, por anio y mes")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class TrainerWorkloadController {

    private final TrainerWorkloadService service;

    public TrainerWorkloadController(TrainerWorkloadService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(summary = "Update trainer workload",
            description = "Registra que un training de un trainer se agendo (ADD) o se cancelo (DELETE): "
                    + "suma o resta su duracion en el mes del training. Requiere el scope workload:write.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Aviso registrado"),
            @ApiResponse(responseCode = "400", description = "Falta un campo, la duracion no es positiva, "
                    + "la fecha no tiene formato yyyy-MM-dd o la accion no es ADD ni DELETE",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Choque con otro aviso simultaneo del mismo trainer; "
                    + "se puede reintentar",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<Void> updateWorkload(@RequestBody @Valid WorkloadUpdateRequest request) {
        service.updateWorkload(request);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/{username}")
    @Operation(summary = "Get trainer workload",
            description = "Resumen completo de un trainer: sus datos y las horas de cada mes, agrupadas por anio. "
                    + "Requiere el scope workload:read.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Resumen del trainer"),
            @ApiResponse(responseCode = "404", description = "Nunca se recibio un aviso de ese trainer",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<TrainerWorkloadResponse> getWorkload(@PathVariable String username) {
        return ResponseEntity.ok(service.getWorkload(username));
    }

    @GetMapping("/{username}/years/{year}/months/{month}")
    @Operation(summary = "Get trainer workload for a month",
            description = "Minutos de entrenamiento de un trainer en un mes puntual. 0 si ese mes no tuvo. "
                    + "Requiere el scope workload:read.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Horas del mes"),
            @ApiResponse(responseCode = "400", description = "El anio no es positivo o el mes no esta entre 1 y 12",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Nunca se recibio un aviso de ese trainer",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<MonthlyWorkloadResponse> getMonthlyWorkload(
            @PathVariable String username,
            @PathVariable @Positive int year,
            @PathVariable @Min(1) @Max(12) int month) {
        return ResponseEntity.ok(service.getMonthlyWorkload(username, year, month));
    }
}
