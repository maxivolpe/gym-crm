package com.gymcrm.config;

import com.gymcrm.security.SecurityConfig;
import com.gymcrm.web.logging.TransactionIdFilter;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

import java.util.List;

/**
 * Metadatos de la API y el esquema de seguridad "bearerAuth" (JWT) que referencian los
 * {@code @SecurityRequirement} de los controllers (Nota 19). No se registra como requisito
 * GLOBAL: cada operacion protegida lo declara individualmente, para que el candado de Swagger UI
 * refleje exactamente que endpoints piden autenticacion y cuales no (alta, login y catalogo publico).
 * En Swagger UI: hacer login, copiar el token en el boton "Authorize" y probar el resto.
 */
@Configuration
public class OpenApiConfig {

    /** Nombre del esquema; los {@code @SecurityRequirement(name = ...)} de los controllers lo referencian. */
    public static final String BEARER_AUTH = "bearerAuth";

    @Bean
    public OpenAPI gymCrmOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Gym CRM API")
                        .version("1.0")
                        .description("API REST del Gym CRM: alta y gestion de Trainees/Trainers y sus trainings. "
                                + "Autenticacion con JWT: POST /api/auth/login (o el alta de perfil) entrega el "
                                + "token y el resto de los endpoints lo piden como 'Authorization: Bearer <token>'."))
                .components(new Components().addSecuritySchemes(BEARER_AUTH,
                        new SecurityScheme()
                                .name(BEARER_AUTH)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }

    /**
     * El logout lo atiende el {@code LogoutFilter} de Spring Security, no un controller, asi que
     * springdoc no lo descubre solo: se agrega a mano para que figure en Swagger UI.
     */
    @Bean
    public OpenApiCustomizer logoutOperation() {
        return openApi -> openApi.path(SecurityConfig.LOGOUT_PATH, new PathItem().post(new Operation()
                .addTagsItem("Auth")
                .summary("Logout")
                .description("Revoca el token Bearer con el que se hace el request: desde ese momento deja de "
                        + "ser valido aunque no haya expirado.")
                .security(List.of(new SecurityRequirement().addList(BEARER_AUTH)))
                .responses(new ApiResponses()
                        .addApiResponse("204", new ApiResponse().description("Token revocado"))
                        .addApiResponse("401", new ApiResponse().description(
                                "Falta el token Bearer o es invalido, expirado o ya fue revocado")))));
    }

    /**
     * Documenta, en TODAS las respuestas de la API, la cabecera {@code X-Transaction-Id}: el id que gym-crm genera
     * para cada request, que aparece en sus logs y en los del microservicio al que avisa, y que los errores traen
     * tambien en el cuerpo ({@code transactionId}). Corre al final para alcanzar tambien al logout, que se agrega
     * a mano en {@link #logoutOperation()}.
     */
    @Bean
    @Order(Ordered.LOWEST_PRECEDENCE)
    public OpenApiCustomizer transactionIdResponseHeader() {
        return openApi -> openApi.getPaths().values().forEach(pathItem -> pathItem.readOperations()
                .forEach(operation -> operation.getResponses().values().forEach(response -> response.addHeaderObject(
                        TransactionIdFilter.TRANSACTION_ID_HEADER,
                        new Header().description("Id de la transaccion: el mismo que figura en los logs de gym-crm y "
                                        + "de trainer-workload-service")
                                .schema(new StringSchema())))));
    }
}
