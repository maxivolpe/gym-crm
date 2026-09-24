package com.gymcrm;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.gymcrm.console.ConsoleRunner;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Recorre la API REST completa contra el contexto REAL (servicios + Hibernate/H2 + filtros +
 * exception handler + springdoc), sin mocks. Verifica de punta a punta los requisitos del PDF de
 * Task_Rest (endpoints, Notas 2-19) que los tests de slice, al mockear los services, no pueden
 * probar: cascade delete, serializacion de colecciones LAZY, orden autenticacion/lookup, ausencia
 * de datos sensibles en los logs y documentacion Swagger.
 *
 * <p>Usa su propia base H2 en memoria ({@code restit}) para no compartir estado con el otro
 * {@code @SpringBootTest} del proyecto (tests independientes, FIRST).</p>
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:restit;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class RestApiIntegrationTest {

    private static final MediaType JSON = MediaType.APPLICATION_JSON;
    private static final String AUTH = "Authorization";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationContext context;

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

    private record Account(String username, String password) {
        String basic() {
            return RestApiIntegrationTest.basic(username, password);
        }
    }

    private static String basic(String username, String password) {
        String raw = username + ":" + password;
        return "Basic " + Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private Account registerTrainee(String firstName, String lastName) throws Exception {
        String body = mockMvc.perform(post("/api/trainees").contentType(JSON)
                        .content("{\"firstName\":\"" + firstName + "\",\"lastName\":\"" + lastName + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return new Account(JsonPath.read(body, "$.username"), JsonPath.read(body, "$.password"));
    }

    private Account registerTrainer(String firstName, String lastName, String specialization) throws Exception {
        String body = mockMvc.perform(post("/api/trainers").contentType(JSON)
                        .content("{\"firstName\":\"" + firstName + "\",\"lastName\":\"" + lastName
                                + "\",\"specialization\":\"" + specialization + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return new Account(JsonPath.read(body, "$.username"), JsonPath.read(body, "$.password"));
    }

    private String trainingBody(Account trainee, Account trainer, String name) {
        return "{\"traineeUsername\":\"" + trainee.username() + "\",\"trainerUsername\":\""
                + trainer.username() + "\",\"trainingName\":\"" + name
                + "\",\"trainingDate\":\"2026-03-01\",\"trainingDuration\":45}";
    }

    private void addTraining(Account caller, Account trainee, Account trainer, String name) throws Exception {
        mockMvc.perform(post("/api/trainings").header(AUTH, caller.basic()).contentType(JSON)
                        .content(trainingBody(trainee, trainer, name)))
                .andExpect(status().isOk());
    }

    /** Login: username y password en el body de un POST, nunca en la URL (fix pedido por el mentor). */
    private ResultActions login(String username, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login").contentType(JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"));
    }

    private String changePasswordBody(String username, String oldPassword, String newPassword) {
        return "{\"username\":\"" + username + "\",\"oldPassword\":\"" + oldPassword
                + "\",\"newPassword\":\"" + newPassword + "\"}";
    }

    private void assertNoSeLogueo(String secret) {
        String all = logs.list.stream()
                .map(e -> e.getFormattedMessage()
                        + (e.getThrowableProxy() != null ? " " + e.getThrowableProxy().getMessage() : ""))
                .collect(Collectors.joining("\n"));
        assertFalse(all.contains(secret), "un dato sensible termino en el log: " + secret);
    }

    // ------------------------------------------------ 1-2: registro (POST, sin auth)

    @Test
    void registrar_devuelve201ConLocationApuntandoAlPerfilCreado() throws Exception {
        MvcResult trainee = mockMvc.perform(post("/api/trainees").contentType(JSON)
                        .content("{\"firstName\":\"Lia\",\"lastName\":\"Loc\"}"))
                .andExpect(status().isCreated()).andReturn();
        String traineeUser = JsonPath.read(trainee.getResponse().getContentAsString(), "$.username");
        assertNotNull(trainee.getResponse().getHeader("Location"), "falta la cabecera Location en el 201");
        assertTrue(trainee.getResponse().getHeader("Location").endsWith("/api/trainees/" + traineeUser));

        MvcResult trainer = mockMvc.perform(post("/api/trainers").contentType(JSON)
                        .content("{\"firstName\":\"Lia\",\"lastName\":\"Loc\",\"specialization\":\"YOGA\"}"))
                .andExpect(status().isCreated()).andReturn();
        String trainerUser = JsonPath.read(trainer.getResponse().getContentAsString(), "$.username");
        assertNotNull(trainer.getResponse().getHeader("Location"), "falta la cabecera Location en el 201");
        assertTrue(trainer.getResponse().getHeader("Location").endsWith("/api/trainers/" + trainerUser));
    }

    @Test
    void registroSinApellido_devuelve400ConElDetalleDelCampo_Nota4() throws Exception {
        mockMvc.perform(post("/api/trainees").contentType(JSON).content("{\"firstName\":\"Solo\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.lastName").exists());
    }

    @Test
    void registroDeTrainerConEspecialidadDesconocida_esRechazado() throws Exception {
        mockMvc.perform(post("/api/trainers").contentType(JSON)
                        .content("{\"firstName\":\"A\",\"lastName\":\"B\",\"specialization\":\"NO_EXISTE\"}"))
                .andExpect(status().is4xxClientError());
    }

    // ------------------------------------------------ Nota 2: no se puede ser trainee y trainer

    @Test
    void unaPersonaNoPuedeSerTraineeYTrainerALaVez_Nota2() throws Exception {
        Account trainee = registerTrainee("Sam", "Roe");
        Account trainer = registerTrainer("Sam", "Roe", "YOGA");
        assertNotEquals(trainee.username(), trainer.username());

        mockMvc.perform(get("/api/trainers/" + trainee.username()).header(AUTH, trainee.basic()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/trainees/" + trainer.username()).header(AUTH, trainer.basic()))
                .andExpect(status().isNotFound());
    }

    // ------------------------------------------------ 3-4: login / change login

    @Test
    void loginYCambioDePassword_conLaNuevaPasswordSeAutentica() throws Exception {
        Account a = registerTrainee("Pass", "Word");
        login(a.username(), a.password()).andExpect(status().isOk());
        login(a.username(), "incorrecta").andExpect(status().isUnauthorized());

        mockMvc.perform(put("/api/auth/password").contentType(JSON)
                        .content(changePasswordBody(a.username(), a.password(), "NuevaClave123")))
                .andExpect(status().isOk());

        login(a.username(), a.password()).andExpect(status().isUnauthorized());
        login(a.username(), "NuevaClave123").andExpect(status().isOk());

        // con el password actual incorrecto no se cambia nada
        mockMvc.perform(put("/api/auth/password").contentType(JSON)
                        .content(changePasswordBody(a.username(), "incorrecta", "Otra123456")))
                .andExpect(status().isUnauthorized());
        login(a.username(), "NuevaClave123").andExpect(status().isOk());
    }

    @Test
    void loginYChangeLogin_exigenSusCamposObligatorios_Nota4() throws Exception {
        mockMvc.perform(post("/api/auth/login").contentType(JSON).content("{}")).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/auth/login").contentType(JSON)
                        .content("{\"username\":\"Ana.Lopez\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/auth/login").contentType(JSON)
                        .content("{\"username\":\"Ana.Lopez\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/auth/password").contentType(JSON)
                        .content("{\"username\":\"Ana.Lopez\",\"newPassword\":\"Nueva12345\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/auth/password").contentType(JSON)
                        .content("{\"oldPassword\":\"vieja\",\"newPassword\":\"Nueva12345\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/auth/password").contentType(JSON)
                        .content("{\"username\":\"Ana.Lopez\",\"oldPassword\":\"vieja\"}"))
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------ 5-9: perfiles

    @Test
    void perfil_serializaIsActiveConSuNombreLiteral_Nota13() throws Exception {
        Account a = registerTrainee("Isa", "Act");
        mockMvc.perform(get("/api/trainees/" + a.username()).header(AUTH, a.basic()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive", is(true)))
                .andExpect(jsonPath("$.active").doesNotExist());
    }

    @Test
    void perfilDeTrainee_conTrainersAsignados_serializaLaColeccionLazy() throws Exception {
        mockMvc.perform(get("/api/trainees/John.Doe").header(AUTH, basic("John.Doe", "aB3dE9fG1h")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainersList[*].trainerUsername", hasItem("Mike.Smith")))
                .andExpect(jsonPath("$.trainersList[0].trainerSpecialization").exists());
    }

    @Test
    void perfilDeTrainer_conTraineesAsignados_serializaLaColeccionLazy() throws Exception {
        mockMvc.perform(get("/api/trainers/Mike.Smith").header(AUTH, basic("Mike.Smith", "kL9wE2rT5y")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.traineesList[*].traineeUsername", hasItem("John.Doe")))
                .andExpect(jsonPath("$.specialization", is("FITNESS")));
    }

    @Test
    void putDePerfilDeTrainee_esIdempotente_yElUsernameNoSePuedeCambiar_Notas7y9() throws Exception {
        Account a = registerTrainee("Put", "Idem");
        String body = "{\"username\":\"otro.usuario\",\"firstName\":\"Put\",\"lastName\":\"Idem\","
                + "\"dateOfBirth\":\"1990-01-01\",\"address\":\"Calle 1\",\"isActive\":true}";

        String first = mockMvc.perform(put("/api/trainees/" + a.username()).header(AUTH, a.basic())
                        .contentType(JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username", is(a.username())))
                .andReturn().getResponse().getContentAsString();
        String second = mockMvc.perform(put("/api/trainees/" + a.username()).header(AUTH, a.basic())
                        .contentType(JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertEquals(first, second);
    }

    @Test
    void putDePerfilDeTrainer_laEspecialidadEsSoloLectura() throws Exception {
        Account trainer = registerTrainer("Esp", "Fija", "YOGA");
        mockMvc.perform(put("/api/trainers/" + trainer.username()).header(AUTH, trainer.basic())
                        .contentType(JSON)
                        .content("{\"firstName\":\"Esp\",\"lastName\":\"Fija\",\"specialization\":\"CARDIO\",\"isActive\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.specialization", is("YOGA")));
    }

    // ------------------------------------------------ 7 + Nota 10: hard delete en cascada

    @Test
    void borrarTrainee_esHardDeleteYBorraEnCascadaSusTrainings_Nota10() throws Exception {
        Account trainee = registerTrainee("Del", "Cascada");
        Account trainer = registerTrainer("Cas", "Trainer", "ZUMBA");
        addTraining(trainee, trainee, trainer, "A borrar");
        mockMvc.perform(get("/api/trainers/" + trainer.username() + "/trainings").header(AUTH, trainer.basic()))
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(delete("/api/trainees/" + trainee.username()).header(AUTH, trainee.basic()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/trainers/" + trainer.username() + "/trainings").header(AUTH, trainer.basic()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        // hard delete: la cuenta ya no existe, ni siquiera puede autenticarse
        login(trainee.username(), trainee.password()).andExpect(status().isUnauthorized());
    }

    @Test
    void deleteRepetido_devuelve401PorqueLaCuentaYaNoExiste_yNoDejaAveriguarQueUsernamesExisten() throws Exception {
        Account borrado = registerTrainee("Del", "Dos");
        Account otro = registerTrainee("Del", "Otro");

        mockMvc.perform(delete("/api/trainees/" + borrado.username()).header(AUTH, borrado.basic()))
                .andExpect(status().isOk());
        // Hard delete (Nota 10): las credenciales desaparecen con la cuenta, asi que el DELETE repetido
        // ya no autentica. Devolver 404 exigiria mirar el path ANTES de autenticar y regalaria a
        // cualquiera la lista de usernames existentes. El estado del servidor no cambia: sigue siendo idempotente.
        mockMvc.perform(delete("/api/trainees/" + borrado.username()).header(AUTH, borrado.basic()))
                .andExpect(status().isUnauthorized());

        // otro usuario autenticado recibe lo mismo (403) exista o no el username del path
        mockMvc.perform(get("/api/trainees/" + borrado.username()).header(AUTH, otro.basic()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/trainees/" + otro.username()).header(AUTH, otro.basic()))
                .andExpect(status().isOk());
    }

    // ------------------------------------------------ 10-11: trainers del trainee

    @Test
    void trainersNoAsignados_yActualizacionDeLaLista_reemplazaYPermiteVaciarla() throws Exception {
        Account trainee = registerTrainee("Lis", "Ta");
        Account trainer = registerTrainer("Lis", "Trainer", "YOGA");

        mockMvc.perform(get("/api/trainees/" + trainee.username() + "/unassigned-trainers")
                        .header(AUTH, trainee.basic()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].trainerUsername", hasItem(trainer.username())));

        String assign = "{\"trainersList\":[{\"trainerUsername\":\"" + trainer.username() + "\"}]}";
        String first = mockMvc.perform(put("/api/trainees/" + trainee.username() + "/trainers")
                        .header(AUTH, trainee.basic()).contentType(JSON).content(assign))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].trainerUsername", is(trainer.username())))
                .andReturn().getResponse().getContentAsString();
        String second = mockMvc.perform(put("/api/trainees/" + trainee.username() + "/trainers")
                        .header(AUTH, trainee.basic()).contentType(JSON).content(assign))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertEquals(first, second, "PUT debe ser idempotente");

        mockMvc.perform(get("/api/trainees/" + trainee.username() + "/unassigned-trainers")
                        .header(AUTH, trainee.basic()))
                .andExpect(jsonPath("$[*].trainerUsername", org.hamcrest.Matchers.not(hasItem(trainer.username()))));

        // PUT reemplaza la coleccion: mandar [] tiene que poder desasignar a todos
        mockMvc.perform(put("/api/trainees/" + trainee.username() + "/trainers")
                        .header(AUTH, trainee.basic()).contentType(JSON).content("{\"trainersList\":[]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void actualizarLaListaDeTrainers_sinElCampoObligatorio_devuelve400() throws Exception {
        Account trainee = registerTrainee("Sin", "Lista");
        mockMvc.perform(put("/api/trainees/" + trainee.username() + "/trainers")
                        .header(AUTH, trainee.basic()).contentType(JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------ 12-14: trainings

    @Test
    void agendarYListarTrainings_ConFiltros() throws Exception {
        Account trainee = registerTrainee("Tra", "Inee");
        Account trainer = registerTrainer("Tra", "Iner", "YOGA");
        addTraining(trainee, trainee, trainer, "Sesion 1");

        mockMvc.perform(get("/api/trainees/" + trainee.username() + "/trainings").header(AUTH, trainee.basic()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].trainingName", is("Sesion 1")))
                .andExpect(jsonPath("$[0].trainingType", is("YOGA")))
                .andExpect(jsonPath("$[0].trainingDuration", is(45)))
                .andExpect(jsonPath("$[0].trainingDate", is("2026-03-01")))
                .andExpect(jsonPath("$[0].trainerName", is("Tra Iner")));
        mockMvc.perform(get("/api/trainees/" + trainee.username() + "/trainings").header(AUTH, trainee.basic())
                        .param("trainingType", "FITNESS"))
                .andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/api/trainees/" + trainee.username() + "/trainings").header(AUTH, trainee.basic())
                        .param("periodFrom", "2026-03-01").param("periodTo", "2026-03-31"))
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(get("/api/trainers/" + trainer.username() + "/trainings").header(AUTH, trainer.basic()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].traineeName", is("Tra Inee")));
    }

    @Test
    void agendarUnTraining_lo_hacenSusDosPartes_yUnTerceroAutenticadoNo() throws Exception {
        Account trainee = registerTrainee("Par", "Uno");
        Account trainer = registerTrainer("Par", "Dos", "YOGA");
        Account tercero = registerTrainee("Ter", "Cero");

        mockMvc.perform(post("/api/trainings").header(AUTH, tercero.basic()).contentType(JSON)
                        .content(trainingBody(trainee, trainer, "Ajena")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/trainees/" + trainee.username() + "/trainings").header(AUTH, trainee.basic()))
                .andExpect(jsonPath("$", hasSize(0)));

        addTraining(trainer, trainee, trainer, "Lo agenda el trainer");
        addTraining(trainee, trainee, trainer, "Lo agenda el trainee");
        mockMvc.perform(get("/api/trainees/" + trainee.username() + "/trainings").header(AUTH, trainee.basic()))
                .andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void laDemoDeConsola_estaApagadaPorDefecto_yNoSiembraDatosExtra() throws Exception {
        assertTrue(context.getBeansOfType(ConsoleRunner.class).isEmpty());
        // Laura.Perez es la cuenta que crea esa demo al correr
        login("Laura.Perez", "nuevaPass99").andExpect(status().isUnauthorized());
    }

    @Test
    void noHayUpdateNiDeleteDeTrainingsPorRest_Nota6() throws Exception {
        mockMvc.perform(put("/api/trainings")).andExpect(status().isMethodNotAllowed());
        mockMvc.perform(delete("/api/trainings/1")).andExpect(status().is4xxClientError());
    }

    // ------------------------------------------------ 15-16 + Nota 9: activar/desactivar

    @Test
    void activarDesactivar_noEsIdempotente_paraTraineeYTrainer_Nota9() throws Exception {
        Account trainee = registerTrainee("Tog", "Gle");
        Account trainer = registerTrainer("Tog", "Trainer", "CARDIO");
        for (var entry : Map.of("trainees", trainee, "trainers", trainer).entrySet()) {
            String url = "/api/" + entry.getKey() + "/" + entry.getValue().username() + "/status";
            String auth = entry.getValue().basic();
            mockMvc.perform(patch(url).header(AUTH, auth).contentType(JSON).content("{\"isActive\":false}"))
                    .andExpect(status().isOk());
            mockMvc.perform(patch(url).header(AUTH, auth).contentType(JSON).content("{\"isActive\":false}"))
                    .andExpect(status().isConflict());
            mockMvc.perform(get("/api/" + entry.getKey() + "/" + entry.getValue().username()).header(AUTH, auth))
                    .andExpect(jsonPath("$.isActive", is(false)));
            mockMvc.perform(patch(url).header(AUTH, auth).contentType(JSON).content("{\"isActive\":true}"))
                    .andExpect(status().isOk());
            mockMvc.perform(patch(url).header(AUTH, auth).contentType(JSON).content("{\"isActive\":true}"))
                    .andExpect(status().isConflict());
        }
    }

    // ------------------------------------------------ 17 + Nota 14: catalogo constante

    @Test
    void trainingTypes_devuelveElCatalogo_ySoloSePuedeLeer_Nota14() throws Exception {
        Account a = registerTrainee("Cat", "Alogo");
        mockMvc.perform(get("/api/training-types").header(AUTH, a.basic()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(6)))
                .andExpect(jsonPath("$[0].trainingType").exists())
                .andExpect(jsonPath("$[0].trainingTypeId").exists());
        mockMvc.perform(post("/api/training-types").header(AUTH, a.basic()).contentType(JSON).content("{}"))
                .andExpect(status().isMethodNotAllowed());
    }

    // ------------------------------------------------ Nota 3: autenticacion antes de ejecutar

    @Test
    void todosLosEndpointsProtegidos_rechazanUnRequestSinCredenciales_Nota3() throws Exception {
        mockMvc.perform(get("/api/trainees/John.Doe")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/trainers/Mike.Smith")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/training-types")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/trainees/John.Doe/trainings")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/trainees/John.Doe/unassigned-trainers")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/trainees/John.Doe")).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/trainees/John.Doe/status").contentType(JSON).content("{\"isActive\":false}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void conPasswordIncorrecta_ningunEndpointEjecutaNada_yNoSePuedeOperarSobreOtroPerfil() throws Exception {
        mockMvc.perform(delete("/api/trainees/John.Doe").header(AUTH, basic("John.Doe", "incorrecta")))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/trainees/John.Doe").header(AUTH, basic("Mike.Smith", "kL9wE2rT5y")))
                .andExpect(status().isForbidden());
        // el trainee sigue existiendo
        mockMvc.perform(get("/api/trainees/John.Doe").header(AUTH, basic("John.Doe", "aB3dE9fG1h")))
                .andExpect(status().isOk());
    }

    @Test
    void alAsignarTrainers_lasCredencialesSeVerificanAntesDeResolverReferencias() throws Exception {
        // Cuenta inexistente + trainer inexistente. Si el lookup del trainer corriera antes de
        // autenticar, la respuesta seria 404 y cualquiera sin credenciales podria enumerar trainers.
        mockMvc.perform(put("/api/trainees/fantasma/trainers").header(AUTH, basic("fantasma", "x"))
                        .contentType(JSON).content("{\"trainersList\":[{\"trainerUsername\":\"No.Existe\"}]}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void alAgendarUnTraining_lasCredencialesSeVerificanAntesDeResolverReferencias() throws Exception {
        mockMvc.perform(post("/api/trainings").header(AUTH, basic("fantasma", "x")).contentType(JSON)
                        .content("{\"traineeUsername\":\"No.Existe\",\"trainerUsername\":\"Tampoco.Existe\","
                                + "\"trainingName\":\"x\",\"trainingDate\":\"2026-03-01\",\"trainingDuration\":30}"))
                .andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------ Notas 4/15/18: errores

    @Test
    void erroresDeSpringMvc_seTraducenAProblemDetailSinRomper() throws Exception {
        Account a = registerTrainee("Err", "Mvc");
        mockMvc.perform(get("/api/trainees/" + a.username() + "/trainings").header(AUTH, a.basic())
                        .param("periodFrom", "no-es-fecha"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/auth/login")).andExpect(status().isMethodNotAllowed());
        mockMvc.perform(get("/api/no-existe")).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/trainees").contentType(MediaType.TEXT_PLAIN).content("x"))
                .andExpect(status().isUnsupportedMediaType());
        mockMvc.perform(post("/api/trainees").contentType(JSON).content("{malformado"))
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------ Nota 17: logging

    @Test
    void lasRespuestasDeErrorLlevanElTransactionIdDelHeader_yElLogPorRequestLoTieneEnElMdc() throws Exception {
        MvcResult result = login("nadie", "incorrecta").andExpect(status().isUnauthorized()).andReturn();
        String header = result.getResponse().getHeader("X-Transaction-Id");
        assertNotNull(header);
        assertEquals(header, JsonPath.read(result.getResponse().getContentAsString(), "$.transactionId"));

        assertTrue(logs.list.stream().anyMatch(e -> e.getLoggerName().endsWith("RequestResponseLoggingFilter")
                        && header.equals(e.getMDCPropertyMap().get("transactionId"))),
                "el log por request deberia llevar el mismo transactionId en el MDC");
    }

    @Test
    void elLogPorRequestIncluyeEndpointRequestYRespuesta_Nota17_2() throws Exception {
        Account a = registerTrainee("Log", "Detalle");
        mockMvc.perform(get("/api/trainees/" + a.username() + "/trainings?trainingType=YOGA")
                .header(AUTH, a.basic())).andExpect(status().isOk());

        String perRequest = logs.list.stream()
                .filter(e -> e.getLoggerName().endsWith("RequestResponseLoggingFilter"))
                .map(ILoggingEvent::getFormattedMessage)
                .filter(m -> m.contains("/trainings"))
                .findFirst().orElse("");
        assertTrue(perRequest.contains("GET /api/trainees/" + a.username() + "/trainings"), perRequest);
        assertTrue(perRequest.contains("trainingType=YOGA"), "los filtros del request deberian verse: " + perRequest);
        assertTrue(perRequest.contains("200"), perRequest);
    }

    @Test
    void ningunPasswordApareceEnLosLogs_alRegistrarLoguearseYCambiarlo() throws Exception {
        Account a = registerTrainee("Log", "Seguro");
        // el login lleva el password en el query string (asi lo pide el PDF): no puede llegar al log
        login(a.username(), a.password()).andExpect(status().isOk());
        mockMvc.perform(get("/api/trainees/" + a.username()).header(AUTH, a.basic())).andExpect(status().isOk());
        mockMvc.perform(put("/api/auth/password").contentType(JSON)
                        .content(changePasswordBody(a.username(), a.password(), "NuevaClave123")))
                .andExpect(status().isOk());

        assertNoSeLogueo(a.password());
        assertNoSeLogueo("NuevaClave123");
    }

    @Test
    void unJsonMalformadoQueContieneUnPassword_noSeFiltraAlLog() throws Exception {
        mockMvc.perform(put("/api/auth/password").contentType(JSON)
                        .content("{\"username\":\"x\",\"oldPassword\":\"y\",\"newPassword\": s3cretoMalformado}"))
                .andExpect(status().isBadRequest());

        assertNoSeLogueo("s3cretoMalformado");
    }

    // ------------------------------------------------ Nota 19: Swagger

    @Test
    void swagger_documentaLos17Endpoints_conSusCodigosDeRespuesta_ySinExponerCredentials() throws Exception {
        String docs = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        Map<String, Map<String, Object>> paths = JsonPath.read(docs, "$.paths");
        int operations = paths.values().stream().mapToInt(Map::size).sum();
        assertEquals(17, operations, "el PDF pide 17 endpoints");

        Map<String, Object> getProfile = JsonPath.read(docs, "$.paths['/api/trainees/{username}'].get.responses");
        assertTrue(getProfile.keySet().containsAll(Set.of("200", "401", "403", "404")),
                "GET perfil deberia documentar 200/401/403/404 pero documenta " + getProfile.keySet());
        Map<String, Object> patch = JsonPath.read(docs, "$.paths['/api/trainees/{username}/status'].patch.responses");
        assertTrue(patch.containsKey("409"), "PATCH activar/desactivar deberia documentar el 409");

        List<String> params = JsonPath.read(docs, "$.paths['/api/trainees/{username}'].get.parameters[*].name");
        assertEquals(List.of("username"), params, "Credentials (viene del header) no es un parametro de la API");
        assertFalse(docs.contains("\"Credentials\""));
        assertTrue(docs.contains("\"basicAuth\""));

        // Login: username y password van en el body de un POST (fix pedido por el mentor), nunca
        // como query params ni en una cabecera.
        Map<String, Object> loginOperation = JsonPath.read(docs, "$.paths['/api/auth/login'].post");
        assertFalse(loginOperation.containsKey("parameters"), "login no deberia tener query params");
        assertFalse(loginOperation.containsKey("security"), "login no usa la cabecera Authorization");
        Map<String, Object> loginRequestFields = JsonPath.read(docs, "$.components.schemas.LoginRequest.properties");
        assertEquals(Set.of("username", "password"), loginRequestFields.keySet());
        Map<String, Object> addTraining = JsonPath.read(docs, "$.paths['/api/trainings'].post.responses");
        assertTrue(addTraining.containsKey("403"), "Add Training documenta el 403 de la regla trainee/trainer");
    }
}
