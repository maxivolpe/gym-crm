package com.gymcrm.config;

import com.gymcrm.web.security.Credentials;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Metadatos de la API y el esquema de seguridad "basicAuth" que referencian los
 * {@code @SecurityRequirement} de los controllers (Nota 19). No se registra como requisito
 * GLOBAL: cada operacion protegida lo declara individualmente, para que el candado de Swagger UI
 * refleje exactamente que endpoints piden autenticacion y cuales no (alta y catalogo publico).
 */
@Configuration
public class OpenApiConfig {

    private static final String BASIC_AUTH = "basicAuth";

    static {
        // Credentials viene de la cabecera Authorization (ya documentada por el esquema basicAuth):
        // sin esto springdoc lo expondria como si fueran parametros username/password de la API.
        SpringDocUtils.getConfig().addRequestWrapperToIgnore(Credentials.class);
    }

    @Bean
    public OpenAPI gymCrmOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Gym CRM API")
                        .version("1.0")
                        .description("API REST del Gym CRM: alta y gestion de Trainees/Trainers y sus trainings."))
                .components(new Components().addSecuritySchemes(BASIC_AUTH,
                        new SecurityScheme()
                                .name(BASIC_AUTH)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("basic")));
    }
}
