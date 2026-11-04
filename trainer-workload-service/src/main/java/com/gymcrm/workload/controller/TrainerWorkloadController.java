package com.gymcrm.workload.controller;

import com.gymcrm.workload.config.OpenApiConfig;
import com.gymcrm.workload.dto.MonthlyWorkloadResponse;
import com.gymcrm.workload.dto.TrainerWorkloadResponse;
import com.gymcrm.workload.service.TrainerTrainingSummaryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Year;
import java.util.List;

/**
 * API REST de CONSULTA del microservicio (nivel 2 de Richardson: recursos con sustantivos en plural y el verbo HTTP
 * correcto con su codigo de estado). El recurso es "el resumen de entrenamientos de un trainer", guardado en MongoDB.
 *
 * <p>Esta API es de solo lectura: los avisos de gym-crm (agendar o cancelar un training) ya NO llegan por HTTP sino
 * como mensajes de una cola de ActiveMQ, que consume {@link com.gymcrm.workload.messaging.WorkloadMessageListener}.
 * Asi, gym-crm no necesita que este servicio este vivo para operar.</p>
 */
@RestController
@RequestMapping("/api/trainer-workloads")
@Tag(name = "Trainer workload", description = "Horas de entrenamiento de cada trainer, por anio y mes")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class TrainerWorkloadController {

    private final TrainerTrainingSummaryService service;

    public TrainerWorkloadController(TrainerTrainingSummaryService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Search trainer workloads by name",
            description = "Resumenes de los trainers con ese nombre y apellido EXACTOS (distingue mayusculas), ordenados "
                    + "por username. Puede haber mas de uno: dos trainers distintos pueden llamarse igual. Lista vacia "
                    + "si no hay ninguno. Es la consulta que acelera el indice (firstName, lastName) de MongoDB. "
                    + "Requiere el scope workload:read.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Los resumenes que coinciden (puede ser una lista vacia)"),
            @ApiResponse(responseCode = "400", description = "Falta el nombre o el apellido, o estan vacios",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<List<TrainerWorkloadResponse>> search(
            @Parameter(description = "Nombre del trainer", example = "John")
            @RequestParam @NotBlank @Size(max = 255) String firstName,
            @Parameter(description = "Apellido del trainer", example = "Doe")
            @RequestParam @NotBlank @Size(max = 255) String lastName) {
        return ResponseEntity.ok(service.findByName(firstName, lastName));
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
            @ApiResponse(responseCode = "400", description = "El anio no esta entre 1 y 999999999 (el rango de las fechas "
                    + "de Java) o el mes no esta entre 1 y 12",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Nunca se recibio un aviso de ese trainer",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<MonthlyWorkloadResponse> getMonthlyWorkload(
            @PathVariable String username,
            @PathVariable @Positive @Max(Year.MAX_VALUE) int year,
            @PathVariable @Min(1) @Max(12) int month) {
        return ResponseEntity.ok(service.getMonthlyWorkload(username, year, month));
    }
}
