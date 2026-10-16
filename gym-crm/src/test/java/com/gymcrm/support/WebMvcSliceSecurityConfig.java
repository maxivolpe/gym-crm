package com.gymcrm.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Seguridad PERMISIVA para los tests de slice de los controllers ({@code @WebMvcTest}). Esos tests
 * prueban el controller (mapeo, validacion, codigos de estado, uso del usuario del token), no las
 * reglas de acceso: dejar pasar todo evita que el default de Boot (todo autenticado + CSRF + Basic)
 * ensucie cada test, y el usuario autenticado se inyecta con {@link TestAuth#asUser(String)}.
 * Las reglas reales de la cadena (que endpoints exigen token, 401/403, logout, CORS) se prueban
 * contra el contexto completo en {@code SecurityIntegrationTest}.
 */
@TestConfiguration
public class WebMvcSliceSecurityConfig {

    @Bean
    public SecurityFilterChain sliceSecurityFilterChain(HttpSecurity http) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        return http.build();
    }
}
