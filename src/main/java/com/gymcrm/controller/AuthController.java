package com.gymcrm.controller;

import com.gymcrm.dto.auth.ChangePasswordRequest;
import com.gymcrm.service.AuthenticationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Login (endpoint 3) y Change Login (endpoint 4), con los campos EXACTOS que pide el enunciado:
 * username y password del login llegan como parametros del GET, y username/oldPassword/newPassword
 * del cambio de password llegan en el body del PUT. Son los unicos dos endpoints que reciben las
 * credenciales como datos del request: en el resto (Nota 3) van en la cabecera
 * {@code Authorization: Basic}, porque el PDF no les da un campo password.
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Auth", description = "Login y cambio de password")
public class AuthController {

    private final AuthenticationService authenticationService;

    public AuthController(AuthenticationService authenticationService) {
        this.authenticationService = authenticationService;
    }

    @GetMapping("/login")
    @Operation(summary = "Login",
            description = "Valida username y password. Como exige el enunciado (GET), el password viaja en "
                    + "el query string: usar HTTPS. Esta API lo enmascara en sus propios logs.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Credenciales validas"),
            @ApiResponse(responseCode = "400", description = ApiDescriptions.BAD_REQUEST),
            @ApiResponse(responseCode = "401", description = "Username o password incorrectos")
    })
    public ResponseEntity<Void> login(
            @Parameter(description = "Username del usuario", required = true)
            @RequestParam String username,
            @Parameter(description = "Password del usuario", required = true,
                    schema = @Schema(type = "string", format = "password"))
            @RequestParam String password) {
        authenticationService.authenticate(username, password);
        return ResponseEntity.ok().build();
    }

    @PutMapping("/password")
    @Operation(summary = "Change login",
            description = "Cambia el password. Recibe username, oldPassword y newPassword; verifica el "
                    + "password actual antes de cambiarlo.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Password cambiada"),
            @ApiResponse(responseCode = "400", description = ApiDescriptions.BAD_REQUEST),
            @ApiResponse(responseCode = "401", description = "Username o password actual incorrectos")
    })
    public ResponseEntity<Void> changePassword(@RequestBody @Valid ChangePasswordRequest request) {
        authenticationService.changePassword(request.username(), request.oldPassword(), request.newPassword());
        return ResponseEntity.ok().build();
    }
}
