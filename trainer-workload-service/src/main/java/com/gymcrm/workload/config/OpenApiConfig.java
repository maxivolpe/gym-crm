package com.gymcrm.workload.config;

import com.gymcrm.workload.web.logging.TransactionIdFilter;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.HeaderParameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Metadatos del contrato OpenAPI (Swagger) y el esquema de seguridad "bearerAuth" (JWT) que referencian
 * los {@code @SecurityRequirement} del controller. En Swagger UI se pega un token de servicio en el boton
 * "Authorize" y el candado de cada operacion indica que pide autenticacion.
 */
@Configuration
public class OpenApiConfig {

    /** Nombre del esquema; los {@code @SecurityRequirement(name = ...)} lo referencian. */
    public static final String BEARER_AUTH = "bearerAuth";

    private static final String PROBLEM_JSON = "application/problem+json";

    @Bean
    public OpenAPI trainerWorkloadOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Trainer Workload Service API")
                        .version("1.0")
                        .description("Calcula las horas de entrenamiento de cada trainer por anio y mes a partir de "
                                + "los avisos que manda gym-crm. Toda la API pide un token de servicio JWT "
                                + "(Authorization: Bearer <token>) firmado por gym-crm con scope workload:write "
                                + "para registrar avisos y workload:read para consultar. Cada request lleva un "
                                + "transactionId (cabecera X-Transaction-Id) que aparece en los logs."))
                .components(new Components().addSecuritySchemes(BEARER_AUTH,
                        new SecurityScheme()
                                .name(BEARER_AUTH)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Token de servicio HS256 con iss=gym-crm, aud=trainer-workload-service, "
                                        + "exp y scope.")));
    }

    /**
     * Lo que se repite en TODAS las operaciones de la API, declarado una sola vez en vez de anotar cada metodo:
     * los 401 y 403 (los produce la cadena de seguridad, no el controller, asi que springdoc no los descubre solo)
     * y la cabecera {@code X-Transaction-Id}, que entra opcional y sale siempre.
     */
    @Bean
    public OpenApiCustomizer commonResponsesAndHeaders() {
        return openApi -> openApi.getPaths().entrySet().stream()
                .filter(path -> path.getKey().startsWith("/api/"))
                .forEach(path -> path.getValue().readOperations().forEach(operation -> {
                    operation.getResponses().addApiResponse("401", problemResponse(
                            "Token Bearer ausente, invalido, vencido o no dirigido a este servicio"));
                    operation.getResponses().addApiResponse("403", problemResponse(
                            "El token es valido pero no tiene el scope que pide la operacion"));

                    operation.addParametersItem(new HeaderParameter()
                            .name(TransactionIdFilter.TRANSACTION_ID_HEADER)
                            .required(false)
                            .description("Id de la transaccion (8 a 64 caracteres: letras, numeros y guiones). Lo "
                                    + "manda gym-crm para que los logs de los dos servicios compartan el mismo id; si "
                                    + "falta o no tiene ese formato, el servicio genera uno.")
                            .schema(new StringSchema()));
                    operation.getResponses().values().forEach(response -> response.addHeaderObject(
                            TransactionIdFilter.TRANSACTION_ID_HEADER,
                            new Header().description("Id de la transaccion: el mismo que figura en los logs")
                                    .schema(new StringSchema())));
                }));
    }

    private static ApiResponse problemResponse(String description) {
        return new ApiResponse()
                .description(description)
                .content(new Content().addMediaType(PROBLEM_JSON,
                        new MediaType().schema(new Schema<>().$ref("#/components/schemas/ProblemDetail"))));
    }
}
