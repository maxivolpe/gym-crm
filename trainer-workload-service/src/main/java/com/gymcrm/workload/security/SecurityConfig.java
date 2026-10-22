package com.gymcrm.workload.security;

import org.springframework.boot.actuate.autoconfigure.security.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

/**
 * Seguridad del microservicio (Task_Microservices, punto 7): todos los endpoints de negocio exigen un
 * JWT Bearer firmado con el secreto compartido de servicio (hoy los fabrica a mano scripts/service-token.sh; gym-crm ya
 * no llama a este servicio por HTTP, le avisa por una cola de ActiveMQ). Sin sesion, sin formulario, sin cookies: cada request se autentica
 * sola con su token.
 *
 * <ul>
 *   <li><b>Autenticacion</b>: el Resource Server de Spring lee {@code Authorization: Bearer ...} y valida
 *       con el {@link JwtDecoder} de {@link #jwtDecoder}.</li>
 *   <li><b>Autorizacion</b>: por scope. Consultar horas pide {@code workload:read}. Un token valido sin ese scope
 *       recibe 403.</li>
 *   <li><b>Publico</b>: solo lo que no es negocio: la documentacion Swagger (para poder abrir la UI y
 *       usar su boton "Authorize") y los health/info de Actuator (los chequea Eureka y los orquestadores).
 *       Cualquier otra ruta, exista o no, pide token.</li>
 * </ul>
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    static final int MIN_SECRET_BYTES = 32;

    private static final String WORKLOADS_PATH = "/api/trainer-workloads";
    private static final String[] PUBLIC_DOCUMENTATION = {
            "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**"
    };

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   RestAuthenticationEntryPoint authenticationEntryPoint,
                                                   RestAccessDeniedHandler accessDeniedHandler) throws Exception {
        http
                // CSRF protege a los clientes que se autentican con una COOKIE que el navegador adjunta
                // sola. Aca la credencial es una cabecera que el llamador escribe a mano: no hay nada
                // que falsificar.
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(EndpointRequest.to("health", "info")).permitAll()
                        .requestMatchers(PUBLIC_DOCUMENTATION).permitAll()
                        // El forward interno a /error (Servlet) tiene que conservar el status real.
                        .requestMatchers("/error").permitAll()
                        .requestMatchers(HttpMethod.GET, WORKLOADS_PATH + "/**")
                        .hasAuthority(WorkloadScopes.READ_AUTHORITY)
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(Customizer.withDefaults())
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler));
        return http.build();
    }

    /**
     * Verifica los tokens. Ademas de la firma exige: algoritmo HS256 (se rechaza {@code alg=none} y
     * cualquier otro), emisor esperado, no vencido, que TENGA vencimiento (sin {@code exp} un token
     * valdria para siempre), que tenga {@code sub} (quien llama) y que este dirigido a este servicio.
     */
    @Bean
    public JwtDecoder jwtDecoder(ServiceJwtProperties properties) {
        byte[] secret = requireSecret(properties.secret());
        NimbusJwtDecoder decoder = NimbusJwtDecoder
                .withSecretKey(new SecretKeySpec(secret, "HmacSHA256"))
                .macAlgorithm(MacAlgorithm.HS256)
                .build();

        OAuth2TokenValidator<Jwt> validator = new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(properties.issuer()),
                new JwtClaimValidator<Instant>(JwtClaimNames.EXP, expiration -> expiration != null),
                new JwtClaimValidator<String>(JwtClaimNames.SUB, subject -> subject != null && !subject.isBlank()),
                new AudienceValidator(properties.audience()));
        decoder.setJwtValidator(validator);
        return decoder;
    }

    /** Falla al arrancar, con un mensaje que nombra la variable pero nunca un valor. */
    static byte[] requireSecret(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("Falta el secreto de los tokens de servicio: definir la variable de "
                    + "entorno SERVICE_JWT_SECRET (gymcrm.workload.security.jwt.secret), de al menos "
                    + MIN_SECRET_BYTES + " caracteres. Quien fabrique tokens (scripts/service-token.sh) tiene que usar el mismo");
        }
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("gymcrm.workload.security.jwt.secret es demasiado corto: HS256 exige "
                    + "al menos " + MIN_SECRET_BYTES + " bytes (se recomienda generarlo con `openssl rand -base64 48`)");
        }
        return bytes;
    }
}
