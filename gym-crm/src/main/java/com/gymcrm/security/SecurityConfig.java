package com.gymcrm.security;

import com.gymcrm.security.jwt.JwtAuthenticationFilter;
import com.gymcrm.security.jwt.JwtService;
import com.gymcrm.security.jwt.RevokedTokenStore;
import org.springframework.boot.actuate.autoconfigure.security.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.LogoutFilter;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.time.Clock;

/**
 * Configuracion de Spring Security (Task_Spring_Security). Una API REST con JWT: sin sesion, sin
 * formulario de login, sin cookies.
 *
 * <ul>
 *   <li><b>Autenticacion en todos los endpoints</b> salvo el alta de Trainer/Trainee y el login
 *       (que es lo que entrega el token); ver {@link #securityFilterChain}.</li>
 *   <li><b>Usuario/password + salt + hash</b>: {@link #authenticationManager} con
 *       {@code DaoAuthenticationProvider} y {@link #passwordEncoder} (BCrypt).</li>
 *   <li><b>Token Bearer (JWT)</b>: {@code JwtAuthenticationFilter}.</li>
 *   <li><b>Logout</b>: el DSL {@code .logout(...)} de abajo; revoca el token.</li>
 *   <li><b>CORS</b>: {@link #corsConfigurationSource}, a partir de {@link CorsProperties}.</li>
 *   <li><b>Fuerza bruta</b>: lo aplica {@code AuthenticationServiceImpl} sobre el login.</li>
 * </ul>
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    static final String LOGIN_PATH = "/api/auth/login";
    public static final String LOGOUT_PATH = "/api/auth/logout";

    private static final String[] PUBLIC_DOCUMENTATION = {
            "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**"
    };

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   JwtService jwtService,
                                                   RevokedTokenStore revokedTokenStore,
                                                   RestAuthenticationEntryPoint authenticationEntryPoint,
                                                   RestAccessDeniedHandler accessDeniedHandler,
                                                   CorsConfigurationSource corsConfigurationSource) throws Exception {
        http
                // CSRF protege a los clientes que se autentican con una COOKIE que el navegador
                // adjunta solo. Aca la credencial es una cabecera que el cliente escribe a mano, que
                // un sitio malicioso no puede inyectar: no hay nada que falsificar.
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                // Sin HttpSession: cada request se autentica sola con su token.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth
                        // Unicos endpoints de la API sin token: alta de perfiles y login (Nota 2).
                        .requestMatchers(HttpMethod.POST, "/api/trainees", "/api/trainers", LOGIN_PATH).permitAll()
                        // Documentacion: la pagina de Swagger UI tiene que cargar para poder usar su
                        // boton "Authorize"; las llamadas que hace desde ahi si exigen el token.
                        .requestMatchers(PUBLIC_DOCUMENTATION).permitAll()
                        // Infraestructura: liveness/readiness para el orquestador y el scrape de
                        // Prometheus, que no manda tokens. El resto de /actuator exige autenticacion.
                        .requestMatchers(EndpointRequest.to("health", "info", "prometheus")).permitAll()
                        // El forward interno a /error (Servlet) tiene que conservar el status real.
                        .requestMatchers("/error").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                // ANTES del LogoutFilter: asi, cuando este corre, el token del request ya fue
                // validado y el logout sabe QUE token revocar (y responde 401 si no hay ninguno).
                .addFilterBefore(new JwtAuthenticationFilter(jwtService, revokedTokenStore), LogoutFilter.class)
                .logout(logout -> logout
                        .logoutRequestMatcher(new AntPathRequestMatcher(LOGOUT_PATH, HttpMethod.POST.name()))
                        .addLogoutHandler(new RevokeTokenLogoutHandler(revokedTokenStore))
                        .logoutSuccessHandler(new BearerLogoutSuccessHandler(authenticationEntryPoint)));
        return http.build();
    }

    /**
     * Salt + hash (Nota 2 del enunciado). BCrypt genera una sal aleatoria de 128 bits por cada hash y
     * la guarda DENTRO del resultado ({@code $2a$10$<sal><hash>}), asi que dos usuarios con el mismo
     * password quedan con hashes distintos y no hace falta una columna de sal. Es ademas un hash
     * deliberadamente lento (factor de costo 10 = 2^10 rondas), que encarece la fuerza bruta offline
     * si la base se filtra.
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * El motor del login: delega en un {@code DaoAuthenticationProvider} que busca al usuario con
     * {@link GymUserDetailsService} y compara el password con el hash usando el
     * {@link PasswordEncoder}. Para un username inexistente el provider igual calcula un hash falso
     * (mitigacion de timing attack) y responde el mismo BadCredentials que ante un password malo.
     */
    @Bean
    public AuthenticationManager authenticationManager(UserDetailsService userDetailsService,
                                                       PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }

    /** CORS (Nota 7 del enunciado): ver {@link CorsProperties}. Se aplica antes de autenticar, por eso un preflight OPTIONS no necesita token. */
    @Bean
    public CorsConfigurationSource corsConfigurationSource(CorsProperties properties) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(properties.allowedOrigins());
        configuration.setAllowedMethods(properties.allowedMethods());
        configuration.setAllowedHeaders(properties.allowedHeaders());
        configuration.setExposedHeaders(properties.exposedHeaders());
        // El token viaja en la cabecera Authorization, no en una cookie: no se habilitan credenciales CORS.
        configuration.setAllowCredentials(false);
        configuration.setMaxAge(properties.maxAge());

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    /** Fuente de tiempo unica: inyectada en JWT, bloqueo y revocacion para que los tests puedan fijarla. */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
