package com.gymcrm.controller;

import com.gymcrm.actuator.metrics.MetricNames;
import com.gymcrm.dto.auth.ChangePasswordRequest;
import com.gymcrm.dto.auth.LoginRequest;
import com.gymcrm.service.AuthenticationService;
import io.micrometer.core.annotation.Counted;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Login (endpoint 3) y Change Login (endpoint 4): username/password (y oldPassword/newPassword)
 * viajan en el BODY de un POST/PUT, nunca en la URL. El enunciado original describia el login como
 * GET con username/password como query params; se cambio a POST + body tras el review del mentor:
 * los query params quedan grabados en access logs, proxies y el historial del navegador, algo que
 * HTTPS no evita (protege el viaje de la request, no lo que tu propia infraestructura registra).
 * Son los unicos dos endpoints que reciben las credenciales como datos del request: en el resto
 * (Nota 3) van en la cabecera {@code Authorization: Basic}, porque el PDF no les da un campo
 * password propio.
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Auth", description = "Login y cambio de password")
public class AuthController {

    private final AuthenticationService authenticationService;

    public AuthController(AuthenticationService authenticationService) {
        this.authenticationService = authenticationService;
    }

    @PostMapping("/login")
    @Operation(summary = "Login",
            description = "Valida username y password enviados en el body (nunca en la URL).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Credenciales validas"),
            @ApiResponse(responseCode = "400", description = ApiDescriptions.BAD_REQUEST),
            @ApiResponse(responseCode = "401", description = "Username o password incorrectos")
    })
    // Cuenta solo intentos reales: si el body no pasa @Valid, Spring MVC corta antes de invocar el
    // metodo y el aspecto no se ejecuta. result=failure cuando authenticate() lanza (401).
    @Counted(value = MetricNames.LOGINS, description = MetricNames.LOGINS_DESCRIPTION)
    public ResponseEntity<Void> login(@RequestBody @Valid LoginRequest request) {
        authenticationService.authenticate(request.username(), request.password());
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
