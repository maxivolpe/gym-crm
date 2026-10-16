package com.gymcrm.controller;

import com.gymcrm.actuator.metrics.MetricNames;
import com.gymcrm.config.OpenApiConfig;
import com.gymcrm.dto.auth.ChangePasswordRequest;
import com.gymcrm.dto.auth.LoginRequest;
import com.gymcrm.dto.auth.LoginResponse;
import com.gymcrm.security.AuthenticatedUser;
import com.gymcrm.security.SelfAccessGuard;
import com.gymcrm.service.AuthenticationService;
import io.micrometer.core.annotation.Counted;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Login (endpoint 3) y Change Login (endpoint 4). Username y password viajan en el BODY de un
 * POST/PUT, nunca en la URL: los query params quedan grabados en access logs, proxies y el historial
 * del navegador, algo que HTTPS no evita (review del mentor del modulo REST).
 *
 * <p>Login es publico y es lo que entrega el token JWT; Change Login exige ese token (como todo
 * endpoint salvo el alta y el login) y, ademas, el password actual. El logout
 * ({@code POST /api/auth/logout}) NO esta aca: lo atiende el {@code LogoutFilter} de Spring Security
 * (ver {@code SecurityConfig}) y se documenta en {@code OpenApiConfig}.</p>
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Auth", description = "Login, cambio de password y logout")
public class AuthController {

    private final AuthenticationService authenticationService;

    public AuthController(AuthenticationService authenticationService) {
        this.authenticationService = authenticationService;
    }

    @PostMapping("/login")
    @Operation(summary = "Login",
            description = "Valida username y password enviados en el body (nunca en la URL) y devuelve un "
                    + "JWT para usar como 'Authorization: Bearer <token>'. Tres intentos fallidos bloquean "
                    + "al usuario durante 5 minutos.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Credenciales validas: el body trae el token"),
            @ApiResponse(responseCode = "400", description = ApiDescriptions.BAD_REQUEST),
            @ApiResponse(responseCode = "401", description = "Username o password incorrectos"),
            @ApiResponse(responseCode = "429", description = ApiDescriptions.TOO_MANY_REQUESTS)
    })
    // Cuenta solo intentos reales: si el body no pasa @Valid, Spring MVC corta antes de invocar el
    // metodo y el aspecto no se ejecuta. result=failure cuando login() lanza (401 o 429).
    @Counted(value = MetricNames.LOGINS, description = MetricNames.LOGINS_DESCRIPTION)
    public ResponseEntity<LoginResponse> login(@RequestBody @Valid LoginRequest request) {
        return ResponseEntity.ok(LoginResponse.from(
                authenticationService.login(request.username(), request.password())));
    }

    @PutMapping("/password")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @Operation(summary = "Change login",
            description = "Cambia el password del usuario autenticado. Recibe username, oldPassword y "
                    + "newPassword; verifica el password actual antes de cambiarlo y guarda el nuevo hasheado.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Password cambiada"),
            @ApiResponse(responseCode = "400", description = ApiDescriptions.BAD_REQUEST),
            @ApiResponse(responseCode = "401", description = ApiDescriptions.UNAUTHORIZED
                    + ", o el password actual (oldPassword) es incorrecto"),
            @ApiResponse(responseCode = "403", description = ApiDescriptions.FORBIDDEN),
            @ApiResponse(responseCode = "429", description = ApiDescriptions.TOO_MANY_REQUESTS)
    })
    public ResponseEntity<Void> changePassword(@RequestBody @Valid ChangePasswordRequest request,
                                               @AuthenticationPrincipal AuthenticatedUser caller) {
        SelfAccessGuard.requireSelf(caller, request.username());
        authenticationService.changePassword(request.username(), request.oldPassword(), request.newPassword());
        return ResponseEntity.ok().build();
    }
}
