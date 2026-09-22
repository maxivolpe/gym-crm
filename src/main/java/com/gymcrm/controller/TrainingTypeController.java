package com.gymcrm.controller;

import com.gymcrm.dto.trainingtype.TrainingTypeResponse;
import com.gymcrm.mapper.TrainingTypeMapper;
import com.gymcrm.service.TrainingTypeService;
import com.gymcrm.web.security.AuthPrincipal;
import com.gymcrm.web.security.Credentials;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Endpoint 17: catalogo constante de tipos de entrenamiento (Nota 14: no se crea ni actualiza). */
@RestController
@RequestMapping("/api/training-types")
@Tag(name = "Training types", description = "Catalogo constante de tipos de entrenamiento")
public class TrainingTypeController {

    private final TrainingTypeService trainingTypeService;

    public TrainingTypeController(TrainingTypeService trainingTypeService) {
        this.trainingTypeService = trainingTypeService;
    }

    @GetMapping
    @SecurityRequirement(name = "basicAuth")
    @Operation(summary = "Get training types", description = "Lista el catalogo completo de tipos de entrenamiento.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = ApiDescriptions.OK),
            @ApiResponse(responseCode = "401", description = ApiDescriptions.UNAUTHORIZED)
    })
    public ResponseEntity<List<TrainingTypeResponse>> getTrainingTypes(@AuthPrincipal Credentials credentials) {
        List<TrainingTypeResponse> response = trainingTypeService
                .getAllTrainingTypes(credentials.username(), credentials.password())
                .stream()
                .map(TrainingTypeMapper::toResponse)
                .toList();
        return ResponseEntity.ok(response);
    }
}
