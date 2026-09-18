package com.gymcrm.controller;

import com.gymcrm.dto.auth.ChangePasswordRequest;
import com.gymcrm.service.AuthenticationService;
import com.gymcrm.web.security.AuthPrincipal;
import com.gymcrm.web.security.Credentials;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Login (endpoint 3) y Change Login (endpoint 4). Ambos reciben username/password (y, en el
 * segundo caso, oldPassword) via la cabecera {@code Authorization: Basic}, igual que el resto de
 * los endpoints protegidos: no hay un mecanismo de auth aparte solo para estos dos (Nota 3, DRY).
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
    @SecurityRequirement(name = "basicAuth")
    @Operation(summary = "Login",
            description = "Valida username/password enviados en la cabecera Authorization: Basic.")
    public ResponseEntity<Void> login(@AuthPrincipal Credentials credentials) {
        authenticationService.authenticate(credentials.username(), credentials.password());
        return ResponseEntity.ok().build();
    }

    @PutMapping("/password")
    @SecurityRequirement(name = "basicAuth")
    @Operation(summary = "Change login",
            description = "Cambia el password del usuario autenticado (Authorization: Basic username:oldPassword).")
    public ResponseEntity<Void> changePassword(@AuthPrincipal Credentials credentials,
                                                @RequestBody @Valid ChangePasswordRequest request) {
        authenticationService.changePassword(credentials.username(), credentials.password(), request.newPassword());
        return ResponseEntity.ok().build();
    }
}
