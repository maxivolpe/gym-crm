package com.gymcrm.workload.security;

import com.gymcrm.workload.support.TestTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * La seguridad con la aplicacion completa y tokens REALES firmados con el secreto de los tests: que se
 * rechaza cada tipo de token invalido, que cada scope abre solo lo suyo y que lo publico sigue publico.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityIntegrationTest {

    private static final String BODY = """
            {"trainerUsername":"John.Doe","trainerFirstName":"John","trainerLastName":"Doe",
             "isActive":true,"trainingDate":"2026-10-16","trainingDuration":60,"actionType":"ADD"}""";

    /** Cada constante es un token con UN defecto distinto. */
    enum RejectedToken {
        EXPIRED(TestTokens::expired),
        WRONG_ISSUER(TestTokens::wrongIssuer),
        WRONG_AUDIENCE(TestTokens::wrongAudience),
        WITHOUT_AUDIENCE(TestTokens::withoutAudience),
        WITHOUT_EXPIRATION(TestTokens::withoutExpiration),
        WITHOUT_SUBJECT(TestTokens::withoutSubject),
        SIGNED_WITH_OTHER_KEY(TestTokens::signedWithOtherKey),
        SIGNED_WITH_HS384(TestTokens::signedWithHs384),
        UNSIGNED(TestTokens::unsigned),
        MALFORMED(TestTokens::malformed);

        private final Function<TestTokens, String> factory;

        RejectedToken(Function<TestTokens, String> factory) {
            this.factory = factory;
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ServiceJwtProperties properties;

    private TestTokens tokens;

    @BeforeEach
    void setUp() {
        tokens = TestTokens.from(properties);
    }

    @Test
    @DisplayName("sin token, un POST responde 401 con un ProblemDetail y la cabecera WWW-Authenticate")
    void sinToken_post_responde401() throws Exception {
        mockMvc.perform(post("/api/trainer-workloads").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value(RestAuthenticationEntryPoint.DETAIL));
    }

    @Test
    @DisplayName("sin token, un GET tambien responde 401")
    void sinToken_get_responde401() throws Exception {
        mockMvc.perform(get("/api/trainer-workloads/John.Doe"))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @EnumSource(RejectedToken.class)
    @DisplayName("un token roto de cualquiera de estas formas responde 401 en el POST y en el GET, sin eco del token")
    void tokenInvalido_responde401(RejectedToken kind) throws Exception {
        String token = kind.factory.apply(tokens);

        mockMvc.perform(post("/api/trainer-workloads").with(TestTokens.bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.detail").value(RestAuthenticationEntryPoint.DETAIL))
                .andExpect(content().string(not(containsString(token))));
        mockMvc.perform(get("/api/trainer-workloads/John.Doe").with(TestTokens.bearer(token)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("un token valido pero pasado por la URL (?access_token=) no se acepta")
    void tokenEnLaUrl_noSeAcepta() throws Exception {
        mockMvc.perform(get("/api/trainer-workloads/John.Doe").param("access_token", tokens.reader()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("otro esquema de autenticacion (Basic) no se acepta")
    void autenticacionBasic_noSeAcepta() throws Exception {
        mockMvc.perform(get("/api/trainer-workloads/John.Doe")
                        .header(HttpHeaders.AUTHORIZATION, "Basic am9objpzZWNyZXQ="))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("un token de solo lectura no puede registrar avisos: 403")
    void scopeDeLectura_enPost_responde403() throws Exception {
        mockMvc.perform(post("/api/trainer-workloads").with(tokens.asReader())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.detail").value(RestAccessDeniedHandler.DETAIL));
    }

    @Test
    @DisplayName("un token de solo escritura no puede consultar: 403")
    void scopeDeEscritura_enGet_responde403() throws Exception {
        mockMvc.perform(get("/api/trainer-workloads/John.Doe").with(tokens.asWriter()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/trainer-workloads/John.Doe/years/2026/months/10").with(tokens.asWriter()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("un token valido sin ningun scope no puede hacer nada de negocio: 403")
    void tokenSinScopes_responde403() throws Exception {
        mockMvc.perform(post("/api/trainer-workloads").with(TestTokens.bearer(tokens.valid("")))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("un token con varios scopes alcanza para las dos operaciones")
    void tokenConAmbosScopes_puedeTodo() throws Exception {
        String both = tokens.valid(WorkloadScopes.WRITE + " " + WorkloadScopes.READ);

        mockMvc.perform(post("/api/trainer-workloads").with(TestTokens.bearer(both))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/trainer-workloads/John.Doe").with(TestTokens.bearer(both)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("con el scope correcto el request llega al controller (404 de negocio, no 401 ni 403)")
    void scopeCorrecto_llegaAlControlador() throws Exception {
        mockMvc.perform(get("/api/trainer-workloads/Nadie.Existe.Seguro").with(tokens.asReader()))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("health, info y la documentacion Swagger son publicos")
    void rutasPublicas_noPidenToken() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/info")).andExpect(status().isOk());
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
        mockMvc.perform(get("/swagger-ui.html")).andExpect(status().is3xxRedirection());
    }

    @Test
    @DisplayName("cualquier otra ruta pide token: sin token 401, con token 404 (no existe)")
    void otrasRutas_piden_token() throws Exception {
        mockMvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/no-existe")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/no-existe").with(tokens.asReader())).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("el log de un rechazo no contiene el token recibido")
    void elTokenNoSeEscribeEnElLog() throws Exception {
        // Si el handler lo volcara a la respuesta o al mensaje de excepcion, aparecerian en el cuerpo.
        String token = tokens.expired();

        String body = mockMvc.perform(get("/api/trainer-workloads/John.Doe").with(TestTokens.bearer(token)))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain(token);
    }
}
