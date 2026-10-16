package com.gymcrm;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.gymcrm.dao.UserDao;
import com.gymcrm.domain.User;
import com.gymcrm.support.MutableClock;
import com.jayway.jsonpath.JsonPath;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Task_Spring_Security de punta a punta contra el contexto REAL (Spring Security + JWT + Hibernate/H2 +
 * filtros), con un reloj controlable para probar expiracion y bloqueo sin esperar. Un requisito por
 * grupo de tests:
 * <ol>
 *   <li>autenticacion en todos los endpoints salvo el alta de perfiles (y el login, que entrega el token);</li>
 *   <li>passwords con salt + hash en la base;</li>
 *   <li>login (usuario/password);</li>
 *   <li>bloqueo de 5 minutos tras 3 logins fallidos;</li>
 *   <li>logout;</li>
 *   <li>Bearer token (JWT) en el alta y el login;</li>
 *   <li>CORS.</li>
 * </ol>
 * Base H2 propia ({@code securityit}). Cada test crea sus propios usuarios, y el tiempo solo avanza:
 * el orden de ejecucion no importa (FIRST).
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:securityit;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@Import(SecurityIntegrationTest.ControllableClock.class)
class SecurityIntegrationTest {

    private static final MediaType JSON = MediaType.APPLICATION_JSON;
    private static final String AUTH = "Authorization";
    private static final String ALLOWED_ORIGIN = "http://localhost:3000";

    /** Reemplaza el reloj del sistema por uno que el test mueve a mano (JWT, bloqueo y revocacion lo comparten). */
    @TestConfiguration
    static class ControllableClock {
        @Bean
        @Primary
        MutableClock controllableClock() {
            return new MutableClock(java.time.Instant.now());
        }
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private MutableClock clock;
    @Autowired
    private UserDao userDao;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private Logger rootLogger;
    private ListAppender<ILoggingEvent> logs;

    @BeforeEach
    void capturarLogs() {
        rootLogger = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        logs = new ListAppender<>();
        logs.start();
        rootLogger.addAppender(logs);
    }

    @AfterEach
    void soltarLogs() {
        rootLogger.detachAppender(logs);
    }

    // ------------------------------------------------------------------ helpers

    private record Account(String username, String password, String token) {
        String bearer() {
            return "Bearer " + token;
        }
    }

    private Account register(String firstName, String lastName) throws Exception {
        String body = mockMvc.perform(post("/api/trainees").contentType(JSON)
                        .content("{\"firstName\":\"" + firstName + "\",\"lastName\":\"" + lastName + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return new Account(JsonPath.read(body, "$.username"), JsonPath.read(body, "$.password"),
                JsonPath.read(body, "$.token"));
    }

    private ResultActions login(String username, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login").contentType(JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"));
    }

    private String loginToken(Account account) throws Exception {
        String body = login(account.username(), account.password()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private ResultActions getProfile(String username, String bearer) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/trainees/" + username);
        return mockMvc.perform(bearer == null ? request : request.header(AUTH, bearer));
    }

    private ResultActions logout(String bearer) throws Exception {
        MockHttpServletRequestBuilder request = post("/api/auth/logout");
        return mockMvc.perform(bearer == null ? request : request.header(AUTH, bearer));
    }

    private String changePasswordBody(String username, String oldPassword, String newPassword) {
        return "{\"username\":\"" + username + "\",\"oldPassword\":\"" + oldPassword
                + "\",\"newPassword\":\"" + newPassword + "\"}";
    }

    // ================================================================== 1. autenticacion en todos los endpoints

    @ParameterizedTest(name = "{0} {1} sin token -> 401")
    @CsvSource({
            "GET,    /api/trainees/John.Doe",
            "PUT,    /api/trainees/John.Doe",
            "DELETE, /api/trainees/John.Doe",
            "PATCH,  /api/trainees/John.Doe/status",
            "GET,    /api/trainees/John.Doe/unassigned-trainers",
            "PUT,    /api/trainees/John.Doe/trainers",
            "GET,    /api/trainees/John.Doe/trainings",
            "GET,    /api/trainers/Mike.Smith",
            "PUT,    /api/trainers/Mike.Smith",
            "PATCH,  /api/trainers/Mike.Smith/status",
            "GET,    /api/trainers/Mike.Smith/trainings",
            "POST,   /api/trainings",
            "GET,    /api/training-types",
            "PUT,    /api/auth/password",
            "POST,   /api/auth/logout",
            "GET,    /actuator/metrics",
            "GET,    /api/ruta-que-no-existe"
    })
    void losEndpointsProtegidos_sinToken_respondenIgual401(String method, String path) throws Exception {
        mockMvc.perform(request(method, path).contentType(JSON).content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"));
    }

    @ParameterizedTest(name = "{0} {1} es publico")
    @CsvSource({
            "POST, /api/trainees",
            "POST, /api/trainers",
            "POST, /api/auth/login",
            "GET,  /v3/api-docs",
            "GET,  /swagger-ui/index.html",
            "GET,  /actuator/health",
            "GET,  /actuator/info"
    })
    void losEndpointsPublicos_noPidenToken(String method, String path) throws Exception {
        int statusCode = mockMvc.perform(request(method, path).contentType(JSON).content("{}"))
                .andReturn().getResponse().getStatus();

        assertNotEquals(401, statusCode, path + " no deberia exigir autenticacion");
        assertNotEquals(403, statusCode, path);
    }

    private static MockHttpServletRequestBuilder request(String method, String path) {
        return switch (method) {
            case "GET" -> get(path);
            case "POST" -> post(path);
            case "PUT" -> put(path);
            case "PATCH" -> patch(path);
            case "DELETE" -> delete(path);
            default -> throw new IllegalArgumentException(method);
        };
    }

    @Test
    void elAlta_aceptaUnTokenVencidoEnLaCabecera_porqueEsUnEndpointPublico() throws Exception {
        Account viejo = register("Token", "Viejo");
        clock.advance(Duration.ofHours(2));

        mockMvc.perform(post("/api/trainees").header(AUTH, viejo.bearer()).contentType(JSON)
                        .content("{\"firstName\":\"Alta\",\"lastName\":\"ConTokenVencido\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void elRechazo401_esUnProblemDetail_conTransactionId_yQuedaEnElLog() throws Exception {
        MvcResult result = getProfile("John.Doe", null).andExpect(status().isUnauthorized()).andReturn();

        assertTrue(result.getResponse().getContentType().startsWith("application/problem+json"));
        String header = result.getResponse().getHeader("X-Transaction-Id");
        assertNotNull(header, "la cabecera tiene que estar aunque el request lo rechace la cadena de seguridad");
        assertEquals(header, JsonPath.read(result.getResponse().getContentAsString(), "$.transactionId"));
        assertEquals(401, (int) JsonPath.read(result.getResponse().getContentAsString(), "$.status"));
        // El log por request corre ANTES que Spring Security: tambien queda registrado el request rechazado.
        assertTrue(logs.list.stream().anyMatch(e -> e.getLoggerName().endsWith("RequestResponseLoggingFilter")
                        && e.getFormattedMessage().contains("GET /api/trainees/John.Doe")
                        && e.getFormattedMessage().contains("response status: 401")
                        && header.equals(e.getMDCPropertyMap().get("transactionId"))),
                "el 401 deberia aparecer en el log por request con su transactionId");
    }

    // ================================================================== 6. token Bearer (JWT)

    @Test
    void elTokenDelAlta_y_elDelLogin_autentican() throws Exception {
        Account a = register("Dos", "Tokens");

        getProfile(a.username(), a.bearer()).andExpect(status().isOk());
        getProfile(a.username(), "Bearer " + loginToken(a)).andExpect(status().isOk());
    }

    @Test
    void elLogin_devuelveElTokenBearerConSuVigencia() throws Exception {
        Account a = register("Login", "Respuesta");

        login(a.username(), a.password()).andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isString())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(1800));
    }

    @Test
    void lasRespuestasQueLlevanUnToken_noSePuedenCachear() throws Exception {
        Account a = register("Sin", "Cache");

        login(a.username(), a.password()).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")));
        mockMvc.perform(post("/api/trainees").contentType(JSON)
                        .content("{\"firstName\":\"Sin\",\"lastName\":\"Cache2\"}"))
                .andExpect(header().string("Cache-Control", containsString("no-store")));
    }

    @Test
    void elEsquemaBearer_noDistingueMayusculas() throws Exception {
        Account a = register("Esquema", "Minuscula");

        getProfile(a.username(), "bearer " + a.token()).andExpect(status().isOk());
        getProfile(a.username(), "BEARER " + a.token()).andExpect(status().isOk());
    }

    @Test
    void unTokenAdulterado_esRechazado() throws Exception {
        Account a = register("Token", "Adulterado");
        String[] parts = a.token().split("\\.");

        getProfile(a.username(), "Bearer " + a.token() + "x").andExpect(status().isUnauthorized());
        getProfile(a.username(), "Bearer " + parts[0] + "." + parts[1] + ".firmaFalsa").andExpect(status().isUnauthorized());
        getProfile(a.username(), "Bearer " + parts[0] + "." + parts[1]).andExpect(status().isUnauthorized());
    }

    @Test
    void unTokenFirmadoConOtraClave_esRechazado() throws Exception {
        Account a = register("Otra", "Clave");
        String foreign = Jwts.builder().subject(a.username()).issuer("gym-crm").id("1")
                .expiration(Date.from(clock.instant().plusSeconds(600)))
                .signWith(Keys.hmacShaKeyFor("una-clave-ajena-de-mas-de-32-bytes-0123456789".getBytes(StandardCharsets.UTF_8)))
                .compact();

        getProfile(a.username(), "Bearer " + foreign).andExpect(status().isUnauthorized());
    }

    @Test
    void unTokenSinFirma_algNone_esRechazado() throws Exception {
        Account a = register("Token", "SinFirma");
        String unsigned = Jwts.builder().subject(a.username()).issuer("gym-crm").id("1")
                .expiration(Date.from(clock.instant().plusSeconds(600))).compact();

        getProfile(a.username(), "Bearer " + unsigned).andExpect(status().isUnauthorized());
    }

    @Test
    void unTokenVence_alPasarLos30Minutos() throws Exception {
        Account a = register("Token", "Vence");

        clock.advance(Duration.ofMinutes(29).plusSeconds(59));
        getProfile(a.username(), a.bearer()).andExpect(status().isOk());

        clock.advance(Duration.ofSeconds(2));
        getProfile(a.username(), a.bearer()).andExpect(status().isUnauthorized());
    }

    @Test
    void otroEsquemaDeAutenticacion_comoBasic_yaNoSeAcepta() throws Exception {
        Account a = register("Ya", "NoBasic");
        String basic = "Basic " + java.util.Base64.getEncoder()
                .encodeToString((a.username() + ":" + a.password()).getBytes(StandardCharsets.UTF_8));

        getProfile(a.username(), basic).andExpect(status().isUnauthorized());
    }

    // ================================================================== 2. salt + hash

    @Test
    void elPasswordSeGuardaHasheadoConBcryptYSal_nuncaEnClaro() throws Exception {
        Account a = register("Hash", "Guardado");

        String stored = userDao.findByUsername(a.username()).map(User::getPassword).orElseThrow();

        assertNotEquals(a.password(), stored);
        assertFalse(stored.contains(a.password()));
        assertTrue(stored.startsWith("$2a$10$"), "BCrypt con factor de costo 10; la sal va embebida en el hash");
        assertEquals(60, stored.length());
        assertTrue(passwordEncoder.matches(a.password(), stored));
    }

    @Test
    void losUsuariosSembradosTambienTienenSuPasswordHasheado() {
        String stored = userDao.findByUsername("John.Doe").map(User::getPassword).orElseThrow();

        assertNotEquals("aB3dE9fG1h", stored);
        assertTrue(passwordEncoder.matches("aB3dE9fG1h", stored));
    }

    @Test
    void cambiarElPassword_guardaUnHashNuevo_conOtraSal() throws Exception {
        Account a = register("Hash", "Cambiado");
        String before = userDao.findByUsername(a.username()).map(User::getPassword).orElseThrow();

        mockMvc.perform(put("/api/auth/password").header(AUTH, a.bearer()).contentType(JSON)
                        .content(changePasswordBody(a.username(), a.password(), "NuevaClave123")))
                .andExpect(status().isOk());

        String after = userDao.findByUsername(a.username()).map(User::getPassword).orElseThrow();
        assertNotEquals(before, after);
        assertTrue(after.startsWith("$2a$10$"));
        assertTrue(passwordEncoder.matches("NuevaClave123", after));
        assertFalse(after.contains("NuevaClave123"));
    }

    @Test
    void elUsernameSigueGenerandoseComoNombrePuntoApellidoConSerial_sinCambios() throws Exception {
        assertEquals("Serial.Repetido", register("Serial", "Repetido").username());
        assertEquals("Serial.Repetido1", register("Serial", "Repetido").username());
        assertEquals("Serial.Repetido2", register("Serial", "Repetido").username());
    }

    // ================================================================== 4. fuerza bruta: 3 fallos -> 5 minutos

    @Test
    void tresLoginsFallidos_bloqueanAlUsuarioCincoMinutos_aunConElPasswordCorrecto() throws Exception {
        Account a = register("Fuerza", "Bruta");

        login(a.username(), "mal1").andExpect(status().isUnauthorized());
        login(a.username(), "mal2").andExpect(status().isUnauthorized());
        login(a.username(), "mal3").andExpect(status().isUnauthorized());

        // Bloqueado: ni siquiera el password correcto sirve, y se informa cuanto esperar.
        login(a.username(), a.password()).andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "300"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.transactionId").exists());

        clock.advance(Duration.ofMinutes(4).plusSeconds(59));
        login(a.username(), a.password()).andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "1"));

        clock.advance(Duration.ofSeconds(1));
        login(a.username(), a.password()).andExpect(status().isOk());
    }

    @Test
    void dosFallosNoBloquean_yUnLoginExitosoReiniciaLaCuenta() throws Exception {
        Account a = register("Dos", "Fallos");

        login(a.username(), "mal1").andExpect(status().isUnauthorized());
        login(a.username(), "mal2").andExpect(status().isUnauthorized());
        login(a.username(), a.password()).andExpect(status().isOk());

        // el acierto borro los 2 fallos: hacen falta 3 nuevos para bloquear
        login(a.username(), "mal3").andExpect(status().isUnauthorized());
        login(a.username(), "mal4").andExpect(status().isUnauthorized());
        login(a.username(), a.password()).andExpect(status().isOk());
    }

    @Test
    void elBloqueoEsPorUsuario_losDemasSiguenPudiendoLoguearse() throws Exception {
        Account bloqueado = register("Esta", "Bloqueado");
        Account libre = register("Esta", "Libre");

        for (int i = 0; i < 3; i++) {
            login(bloqueado.username(), "mal").andExpect(status().isUnauthorized());
        }

        login(bloqueado.username(), bloqueado.password()).andExpect(status().isTooManyRequests());
        login(libre.username(), libre.password()).andExpect(status().isOk());
    }

    @Test
    void unUsernameInexistente_seBloquea_igualQueUnoReal_asiElBloqueoNoRevelaQueUsuariosExisten() throws Exception {
        for (int i = 0; i < 3; i++) {
            login("No.Existe.Nunca", "x").andExpect(status().isUnauthorized());
        }

        login("No.Existe.Nunca", "x").andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "300"));
    }

    @Test
    void despuesDelBloqueo_vuelvenLosTresIntentos() throws Exception {
        Account a = register("Otra", "Ronda");
        for (int i = 0; i < 3; i++) {
            login(a.username(), "mal").andExpect(status().isUnauthorized());
        }
        clock.advance(Duration.ofMinutes(5));

        login(a.username(), "mal").andExpect(status().isUnauthorized());
        login(a.username(), "mal").andExpect(status().isUnauthorized());
        login(a.username(), a.password()).andExpect(status().isOk());
    }

    @Test
    void elBloqueoNoInvalidaLosTokensYaEmitidos_soloFrenaNuevosLogins() throws Exception {
        Account a = register("Token", "Previo");
        for (int i = 0; i < 3; i++) {
            login(a.username(), "mal").andExpect(status().isUnauthorized());
        }

        getProfile(a.username(), a.bearer()).andExpect(status().isOk());
    }

    @Test
    void elCambioDePassword_tienePorDetrasElMismoProtectorDeFuerzaBruta() throws Exception {
        Account a = register("Cambio", "Bruto");

        for (int i = 0; i < 3; i++) {
            mockMvc.perform(put("/api/auth/password").header(AUTH, a.bearer()).contentType(JSON)
                            .content(changePasswordBody(a.username(), "adivinando" + i, "NuevaClave123")))
                    .andExpect(status().isUnauthorized());
        }

        // Un token robado no sirve para adivinar el password actual a fuerza bruta.
        mockMvc.perform(put("/api/auth/password").header(AUTH, a.bearer()).contentType(JSON)
                        .content(changePasswordBody(a.username(), a.password(), "NuevaClave123")))
                .andExpect(status().isTooManyRequests());
        login(a.username(), a.password()).andExpect(status().isTooManyRequests());
    }

    @Test
    void losFallosDeLoginSeLoguean_sinElPassword_yElBloqueoSeAvisa() throws Exception {
        Account a = register("Log", "Bloqueo");
        for (int i = 0; i < 3; i++) {
            login(a.username(), "passwordIncorrecto-" + i).andExpect(status().isUnauthorized());
        }
        login(a.username(), a.password()).andExpect(status().isTooManyRequests());

        String all = logs.list.stream().map(ILoggingEvent::getFormattedMessage).reduce("", (x, y) -> x + "\n" + y);
        assertTrue(all.contains("Credenciales invalidas: username=" + a.username()));
        assertTrue(all.contains("queda bloqueado hasta"));
        assertTrue(all.contains("esta bloqueado hasta"));
        assertFalse(all.contains("passwordIncorrecto"));
        assertFalse(all.contains(a.password()));
    }

    // ================================================================== 5. logout

    @Test
    void logout_revocaElToken_yDeEseMomentoNoSirveMas() throws Exception {
        Account a = register("Logout", "Uno");
        String token = "Bearer " + loginToken(a);
        getProfile(a.username(), token).andExpect(status().isOk());

        logout(token).andExpect(status().isNoContent());

        getProfile(a.username(), token).andExpect(status().isUnauthorized());
        logout(token).andExpect(status().isUnauthorized());
    }

    @Test
    void logout_soloRevocaElTokenUsado_losOtrosTokensDelMismoUsuarioSiguenValidos() throws Exception {
        Account a = register("Logout", "Dos");
        String sessionA = "Bearer " + loginToken(a);
        String sessionB = "Bearer " + loginToken(a);

        logout(sessionA).andExpect(status().isNoContent());

        getProfile(a.username(), sessionA).andExpect(status().isUnauthorized());
        getProfile(a.username(), sessionB).andExpect(status().isOk());
        getProfile(a.username(), a.bearer()).andExpect(status().isOk());
    }

    @Test
    void logout_tambienRevocaElTokenDelAlta() throws Exception {
        Account a = register("Logout", "Alta");

        logout(a.bearer()).andExpect(status().isNoContent());

        getProfile(a.username(), a.bearer()).andExpect(status().isUnauthorized());
    }

    @Test
    void logout_sinToken_oConTokenInvalido_esUn401_comoCualquierEndpointProtegido() throws Exception {
        logout(null).andExpect(status().isUnauthorized());
        logout("Bearer basura").andExpect(status().isUnauthorized());
    }

    @Test
    void logout_soloAtiendeUnPost() throws Exception {
        Account a = register("Logout", "Metodo");

        mockMvc.perform(get("/api/auth/logout").header(AUTH, a.bearer())).andExpect(status().is4xxClientError());
        getProfile(a.username(), a.bearer()).andExpect(status().isOk());
    }

    @Test
    void logout_quedaEnElLog_sinElToken() throws Exception {
        Account a = register("Logout", "Log");

        logout(a.bearer()).andExpect(status().isNoContent());

        String all = logs.list.stream().map(ILoggingEvent::getFormattedMessage).reduce("", (x, y) -> x + "\n" + y);
        assertTrue(all.contains("Logout: token revocado para username=" + a.username()));
        assertFalse(all.contains(a.token()));
    }

    // ================================================================== 3. login: usuario/password

    @Test
    void login_conCredencialesValidas_200_conIncorrectas_401_conMensajeGenerico() throws Exception {
        Account a = register("Mensaje", "Generico");

        login(a.username(), a.password()).andExpect(status().isOk());
        String wrongPassword = login(a.username(), "mal").andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();
        String unknownUser = login("No.Existe.Para.Nada", "mal").andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();

        // Usuario inexistente y password incorrecto son indistinguibles para el cliente.
        assertEquals((String) JsonPath.read(wrongPassword, "$.detail"), JsonPath.read(unknownUser, "$.detail"));
    }

    @Test
    void elPasswordNoViajaPorLaUrl_loginEsPost_yElGetNoExiste() throws Exception {
        Account a = register("Login", "Post");

        mockMvc.perform(get("/api/auth/login").param("username", a.username()).param("password", a.password()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/login").header(AUTH, a.bearer())
                        .param("username", a.username()).param("password", a.password()))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void unaCuentaBorrada_noPuedeLoguearse() throws Exception {
        Account a = register("Cuenta", "Borrada");
        mockMvc.perform(delete("/api/trainees/" + a.username()).header(AUTH, a.bearer())).andExpect(status().isOk());

        login(a.username(), a.password()).andExpect(status().isUnauthorized());
        assertNull(userDao.findByUsername(a.username()).orElse(null));
    }

    // ================================================================== 7. CORS

    @Test
    void cors_elPreflightDeUnOrigenPermitido_seResuelveSinToken() throws Exception {
        mockMvc.perform(options("/api/trainees/John.Doe")
                        .header("Origin", ALLOWED_ORIGIN)
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "authorization,content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", ALLOWED_ORIGIN))
                .andExpect(header().string("Access-Control-Allow-Methods", "GET,POST,PUT,PATCH,DELETE,OPTIONS"))
                .andExpect(header().exists("Access-Control-Allow-Headers"))
                .andExpect(header().string("Access-Control-Max-Age", "3600"));
    }

    @Test
    void cors_elPreflightDeUnOrigenNoPermitido_esRechazado() throws Exception {
        mockMvc.perform(options("/api/trainees/John.Doe")
                        .header("Origin", "http://evil.example")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    void cors_unRequestRealDeUnOrigenPermitido_recibeLasCabecerasYExponeLasUtiles() throws Exception {
        Account a = register("Cors", "Real");

        mockMvc.perform(get("/api/trainees/" + a.username()).header(AUTH, a.bearer()).header("Origin", ALLOWED_ORIGIN))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", ALLOWED_ORIGIN))
                .andExpect(header().string("Access-Control-Expose-Headers",
                        "X-Transaction-Id, Retry-After, Location, WWW-Authenticate"))
                // el token viaja en una cabecera, no en cookies: no se habilitan credenciales CORS
                .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
    }

    @Test
    void cors_tambienResponde401ConLasCabecerasCors_paraQueElFrontLeaElError() throws Exception {
        mockMvc.perform(get("/api/trainees/John.Doe").header("Origin", ALLOWED_ORIGIN))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Access-Control-Allow-Origin", ALLOWED_ORIGIN));
    }

    @Test
    void cors_unOrigenNoPermitido_noRecibeLaCabeceraAllowOrigin() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/trainees/John.Doe").header("Origin", "http://evil.example"))
                .andReturn();

        assertNull(result.getResponse().getHeader("Access-Control-Allow-Origin"));
    }

    // ================================================================== actuator

    @Test
    void actuatorMetrics_conToken_responde_ySinToken_401() throws Exception {
        Account a = register("Actuator", "Metrics");

        mockMvc.perform(get("/actuator/metrics")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/metrics").header(AUTH, a.bearer())).andExpect(status().isOk());
    }
}
