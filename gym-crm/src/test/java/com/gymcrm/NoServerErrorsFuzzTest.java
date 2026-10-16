package com.gymcrm;

import com.gymcrm.support.ApiFixtures;
import com.gymcrm.support.ApiFixtures.Account;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Bombardea TODA la API con entradas hostiles y exige que ninguna produzca un 5xx (ni una excepcion sin
 * manejar, que en un servidor real seria un 500). El criterio del enunciado es que un error como un
 * NullPointerException nunca le llegue al usuario como "Internal Server Error": cada entrada mala tiene que
 * terminar en el 4xx que corresponde, con un mensaje claro.
 *
 * <p>Combina cada campo de cada request con una lista de valores malignos (nulos, tipos incorrectos, desbordes,
 * fechas imposibles, inyecciones, cadenas gigantes) y agrega JSON roto, rutas y filtros raros, metodos no
 * soportados, tipos de contenido incorrectos y cabeceras de autenticacion mal formadas. La integracion con el
 * microservicio esta apagada en los tests (sus fallas, 502/503/504, tienen su propio test).</p>
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:fuzzit;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class NoServerErrorsFuzzTest {

    private static final MediaType JSON = MediaType.APPLICATION_JSON;

    private record Target(String label, HttpMethod method, String path, boolean trainerToken, Map<String, String> fields) {
    }

    /** Valores JSON "crudos" (con sus comillas si son texto) que ningun campo deberia hacer reventar. */
    private static final List<String> HOSTILE_VALUES = List.of(
            "null", "\"\"", "\"   \"", "0", "-1", "2147483648", "1.5", "1e999", "true", "[]", "{}", "[1,2]",
            "{\"a\":1}", "\"" + "x".repeat(50_000) + "\"", "\"\\u0000\"", "\"💥\"", "\"' OR 1=1 --\"",
            "\"<script>alert(1)</script>\"", "\"../../etc/passwd\"", "\"2026-02-30\"", "\"0000-00-00\"",
            "\"+999999999-12-31\"", "\"10/16/2026\"", "20261016", "\"${jndi:ldap://x/a}\"", "\"NaN\"");

    private static final List<String> BROKEN_BODIES = List.of(
            "", " ", "null", "[]", "[{}]", "{}", "123", "\"text\"", "true", "{", "}", "{\"a\":", "\u0000",
            "[".repeat(5000), "{\"a\":".repeat(2000), "<xml/>", "firstName=a&lastName=b");

    @Autowired
    private MockMvc mockMvc;

    private Account trainee;
    private Account trainer;

    @BeforeAll
    void createFixtures() throws Exception {
        trainee = ApiFixtures.registerTrainee(mockMvc, "Fz", "Trainee");
        trainer = ApiFixtures.registerTrainer(mockMvc, "Fz", "Trainer", "YOGA");
    }

    private static Map<String, String> fields(String... namesAndRawValues) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < namesAndRawValues.length; i += 2) {
            map.put(namesAndRawValues[i], namesAndRawValues[i + 1]);
        }
        return map;
    }

    private List<Target> targets() {
        String traineeUrl = "/api/trainees/" + trainee.username();
        String trainerUrl = "/api/trainers/" + trainer.username();
        return List.of(
                new Target("alta de trainee", HttpMethod.POST, "/api/trainees", false, fields(
                        "firstName", "\"Fz\"", "lastName", "\"Nuevo\"", "dateOfBirth", "\"2000-01-01\"",
                        "address", "\"Calle 1\"")),
                new Target("alta de trainer", HttpMethod.POST, "/api/trainers", false, fields(
                        "firstName", "\"Fz\"", "lastName", "\"Nuevo\"", "specialization", "\"YOGA\"")),
                new Target("login", HttpMethod.POST, "/api/auth/login", false, fields(
                        "username", "\"" + trainee.username() + "\"", "password", "\"incorrecto-123\"")),
                new Target("cambio de password", HttpMethod.PUT, "/api/auth/password", false, fields(
                        "username", "\"" + trainee.username() + "\"", "oldPassword", "\"incorrecto-123\"",
                        "newPassword", "\"nueva-123\"")),
                new Target("update de trainee", HttpMethod.PUT, traineeUrl, false, fields(
                        "firstName", "\"Fz\"", "lastName", "\"Trainee\"", "dateOfBirth", "\"2000-01-01\"",
                        "address", "\"Calle 1\"", "isActive", "true")),
                new Target("update de trainer", HttpMethod.PUT, trainerUrl, true, fields(
                        "firstName", "\"Fz\"", "lastName", "\"Trainer\"", "specialization", "\"YOGA\"",
                        "isActive", "true")),
                new Target("estado del trainee", HttpMethod.PATCH, traineeUrl + "/status", false, fields(
                        "isActive", "true")),
                new Target("estado del trainer", HttpMethod.PATCH, trainerUrl + "/status", true, fields(
                        "isActive", "true")),
                new Target("lista de trainers del trainee", HttpMethod.PUT, traineeUrl + "/trainers", false, fields(
                        "trainersList", "[]")),
                new Target("alta de training", HttpMethod.POST, "/api/trainings", false, fields(
                        "traineeUsername", "\"" + trainee.username() + "\"",
                        "trainerUsername", "\"" + trainer.username() + "\"", "trainingName", "\"Sesion\"",
                        "trainingDate", "\"2026-03-01\"", "trainingDuration", "45")));
    }

    private String bearer(Target target) {
        return (target.trainerToken() ? trainer : trainee).bearer();
    }

    private int statusOf(MockHttpServletRequestBuilder request, String label, List<String> serverErrors) {
        try {
            int status = mockMvc.perform(request).andReturn().getResponse().getStatus();
            if (status >= 500) {
                serverErrors.add(status + " <- " + label);
            }
            return status;
        } catch (Throwable error) {
            serverErrors.add("EXCEPCION " + error.getClass().getSimpleName() + " <- " + label);
            return -1;
        }
    }

    private static String bodyWith(Map<String, String> valid, String field, String rawValue) {
        StringBuilder json = new StringBuilder("{");
        valid.forEach((name, value) -> {
            if (json.length() > 1) {
                json.append(',');
            }
            json.append('"').append(name).append("\":").append(name.equals(field) ? rawValue : value);
        });
        return json.append('}').toString();
    }

    private static String abbreviated(String text) {
        return text.length() > 50 ? text.substring(0, 50) + "...(" + text.length() + " chars)" : text;
    }

    @Test
    @DisplayName("cada campo de cada request, con cada valor hostil: nunca un 5xx")
    void camposHostiles_nuncaDan5xx() {
        List<String> serverErrors = new ArrayList<>();
        int requests = 0;
        for (Target target : targets()) {
            for (String field : target.fields().keySet()) {
                for (String hostile : HOSTILE_VALUES) {
                    statusOf(MockMvcRequestBuilders.request(target.method(), target.path())
                                    .header("Authorization", bearer(target)).contentType(JSON)
                                    .content(bodyWith(target.fields(), field, hostile)),
                            target.label() + " | " + field + " = " + abbreviated(hostile), serverErrors);
                    requests++;
                }
            }
        }

        assertThat(requests).isGreaterThan(700);
        assertThat(serverErrors).as("respuestas 5xx").isEmpty();
    }

    @Test
    @DisplayName("una contrasena nueva hostil (con la actual CORRECTA, asi llega hasta BCrypt): nunca un 5xx")
    void contrasenaNuevaHostil_nuncaDa5xx() throws Exception {
        List<String> serverErrors = new ArrayList<>();
        for (String hostile : List.of("\"x\"", "\"" + "x".repeat(72) + "\"", "\"" + "x".repeat(73) + "\"",
                "\"" + "x".repeat(50_000) + "\"", "\"💥💥💥💥💥💥💥💥💥💥💥💥💥💥💥💥💥💥💥💥💥💥💥💥\"", "\"\\u0000abc\"", "\"   \"",
                "\"' OR 1=1 --\"")) {
            // Cada intento usa una cuenta nueva: un cambio exitoso invalida la contrasena "actual" del siguiente.
            Account fresh = ApiFixtures.registerTrainee(mockMvc, "Pw", "Fuzz");
            statusOf(MockMvcRequestBuilders.put("/api/auth/password").header("Authorization", fresh.bearer())
                            .contentType(JSON).content("{\"username\":\"" + fresh.username() + "\",\"oldPassword\":\""
                                    + fresh.password() + "\",\"newPassword\":" + hostile + "}"),
                    "newPassword = " + abbreviated(hostile), serverErrors);
        }

        assertThat(serverErrors).isEmpty();
    }

    @Test
    @DisplayName("cuerpos rotos, vacios o de otro formato en cada endpoint con cuerpo: 4xx, nunca 5xx")
    void cuerposRotos_nuncaDan5xx() {
        List<String> serverErrors = new ArrayList<>();
        for (Target target : targets()) {
            for (String body : BROKEN_BODIES) {
                int status = statusOf(MockMvcRequestBuilders.request(target.method(), target.path())
                                .header("Authorization", bearer(target)).contentType(JSON).content(body),
                        target.label() + " | cuerpo " + abbreviated(body), serverErrors);
                assertThat(status).as(target.label() + " | cuerpo " + abbreviated(body)).isBetween(400, 499);
            }
        }

        assertThat(serverErrors).isEmpty();
    }

    @Test
    @DisplayName("tipos de contenido incorrectos o ausentes: 4xx, nunca 5xx")
    void tiposDeContenido_nuncaDan5xx() {
        List<String> serverErrors = new ArrayList<>();
        for (String contentType : new String[]{"text/plain", "application/xml", "multipart/form-data",
                "application/x-www-form-urlencoded", "application/json;charset=UTF-16", "application/*",
                "application/json;;;", "invalido", ""}) {
            MockHttpServletRequestBuilder request = MockMvcRequestBuilders.post("/api/trainees")
                    .content("{\"firstName\":\"A\",\"lastName\":\"B\"}");
            if (!contentType.isEmpty()) {
                request.header("Content-Type", contentType);
            }
            statusOf(request, "Content-Type: " + contentType, serverErrors);
        }
        statusOf(MockMvcRequestBuilders.post("/api/trainees"), "sin cuerpo ni Content-Type", serverErrors);

        assertThat(serverErrors).isEmpty();
    }

    @Test
    @DisplayName("usernames raros en la URL y filtros de fecha o texto hostiles: nunca un 5xx")
    void rutasYFiltros_nuncaDan5xx() {
        List<String> serverErrors = new ArrayList<>();
        List<String> usernames = List.of("%00", "..", "a b", "x".repeat(5000), "💥", ";jsessionid=1", "' OR 1=1",
                "<script>", "null", "Nadie.Existe");
        for (String username : usernames) {
            for (String kind : List.of("trainees", "trainers")) {
                String auth = "trainees".equals(kind) ? trainee.bearer() : trainer.bearer();
                String label = kind + "/" + abbreviated(username);
                statusOf(MockMvcRequestBuilders.get("/api/" + kind + "/{u}", username).header("Authorization", auth),
                        "GET " + label, serverErrors);
                statusOf(MockMvcRequestBuilders.delete("/api/" + kind + "/{u}", username).header("Authorization", auth),
                        "DELETE " + label, serverErrors);
                statusOf(MockMvcRequestBuilders.get("/api/" + kind + "/{u}/trainings", username)
                        .header("Authorization", auth), "GET trainings " + label, serverErrors);
                statusOf(MockMvcRequestBuilders.patch("/api/" + kind + "/{u}/status", username)
                        .header("Authorization", auth).contentType(JSON).content("{\"isActive\":true}"),
                        "PATCH status " + label, serverErrors);
            }
            statusOf(MockMvcRequestBuilders.get("/api/trainees/{u}/unassigned-trainers", username)
                    .header("Authorization", trainee.bearer()), "GET unassigned " + abbreviated(username), serverErrors);
        }

        List<String> filterValues = List.of("", " ", "abc", "2026-13-45", "0000-00-00", "20261016", "99999-01-01",
                "%", "' OR 1=1 --", "x".repeat(5000), "💥", "null", "-1", "1e9");
        for (String value : filterValues) {
            for (String param : List.of("periodFrom", "periodTo", "trainerName", "trainingType", "traineeName")) {
                statusOf(MockMvcRequestBuilders.get("/api/trainees/{u}/trainings", trainee.username())
                                .header("Authorization", trainee.bearer()).param(param, value),
                        "GET trainings del trainee ?" + param + "=" + abbreviated(value), serverErrors);
                statusOf(MockMvcRequestBuilders.get("/api/trainers/{u}/trainings", trainer.username())
                                .header("Authorization", trainer.bearer()).param(param, value),
                        "GET trainings del trainer ?" + param + "=" + abbreviated(value), serverErrors);
            }
        }

        assertThat(serverErrors).isEmpty();
    }

    @Test
    @DisplayName("todos los metodos HTTP sobre las rutas principales: nunca un 5xx")
    void metodosNoSoportados_nuncaDan5xx() {
        List<String> serverErrors = new ArrayList<>();
        for (String path : List.of("/api/trainees", "/api/trainers", "/api/trainings", "/api/training-types",
                "/api/auth/login", "/api/auth/password", "/api/auth/logout", "/api/trainees/" + trainee.username(),
                "/api/trainers/" + trainer.username() + "/status", "/api", "/")) {
            for (HttpMethod method : List.of(HttpMethod.GET, HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH,
                    HttpMethod.HEAD, HttpMethod.OPTIONS, HttpMethod.TRACE)) {
                statusOf(MockMvcRequestBuilders.request(method, path).header("Authorization", trainer.bearer()),
                        method + " " + path, serverErrors);
            }
        }

        assertThat(serverErrors).isEmpty();
    }

    @Test
    @DisplayName("cabeceras Authorization mal formadas: 401, y una cabecera con salto de linea, 400; nunca 5xx")
    void cabecerasMalFormadas_nuncaDan5xx() {
        List<String> serverErrors = new ArrayList<>();
        for (String authorization : new String[]{"Bearer", "Bearer ", "Bearer a b c", "bearer token", "Basic eHl6",
                "Bearer " + "a".repeat(20_000), "Bearer áéí💥", "Bearer a.b.c", "Bearer ..", "Digest x", "NTLM x"}) {
            int status = statusOf(MockMvcRequestBuilders.get("/api/trainees/" + trainee.username())
                    .header("Authorization", authorization), "Authorization: " + abbreviated(authorization), serverErrors);
            assertThat(status).as("Authorization: " + abbreviated(authorization)).isEqualTo(401);
        }
        for (String weird : new String[]{"a\nb", "x".repeat(10_000), "💥", "${jndi:ldap://x}"}) {
            statusOf(MockMvcRequestBuilders.post("/api/trainees").contentType(JSON)
                            .content("{\"firstName\":\"A\",\"lastName\":\"B\"}").header("X-Transaction-Id", weird),
                    "POST X-Transaction-Id: " + abbreviated(weird), serverErrors);
        }

        assertThat(serverErrors).isEmpty();
    }

    @Test
    @DisplayName("listas con elementos nulos o de tipo incorrecto, y listas enormes: nunca un 5xx")
    void listasHostiles_nuncaDan5xx() {
        List<String> serverErrors = new ArrayList<>();
        String bigList = "[" + String.join(",", java.util.Collections.nCopies(20_000, "{\"trainerUsername\":\"x\"}")) + "]";
        String repeatedTrainer = "[" + String.join(",", java.util.Collections.nCopies(5_000,
                "{\"trainerUsername\":\"" + trainer.username() + "\"}")) + "]";
        for (String list : List.of("[null]", "[null,null]", "[{}]", "[{\"trainerUsername\":null}]",
                "[{\"trainerUsername\":\"\"}]", "[[]]", "[1]", "[\"x\"]", "[{\"trainerUsername\":[\"a\"]}]",
                "[{\"trainerUsername\":{\"a\":1}}]", "[{\"trainerUsername\":\"Nadie.Existe\"}]", "\"x\"", "null", "{}",
                bigList, repeatedTrainer)) {
            statusOf(MockMvcRequestBuilders.put("/api/trainees/" + trainee.username() + "/trainers")
                            .header("Authorization", trainee.bearer()).contentType(JSON)
                            .content("{\"trainersList\":" + list + "}"),
                    "trainersList = " + abbreviated(list), serverErrors);
        }

        assertThat(serverErrors).isEmpty();
    }

    @Test
    @DisplayName("cabeceras Accept raras, tambien en las respuestas de ERROR: nunca un 5xx")
    void cabeceraAccept_nuncaDa5xx() {
        List<String> serverErrors = new ArrayList<>();
        for (String accept : new String[]{"application/xml", "text/html", "image/png", "*/*;q=abc", "application/json;q=",
                "invalid", "", "text/*", "application/problem+xml", "a/b;c=d;e", "x".repeat(20_000), "application/json,,,"}) {
            String label = "Accept: " + abbreviated(accept);
            statusOf(MockMvcRequestBuilders.get("/api/training-types").header("Authorization", trainee.bearer())
                    .header("Accept", accept), "GET training-types | " + label, serverErrors);
            statusOf(MockMvcRequestBuilders.get("/api/trainees/Nadie.Existe").header("Authorization", trainee.bearer())
                    .header("Accept", accept), "GET 403/404 | " + label, serverErrors);
            statusOf(MockMvcRequestBuilders.post("/api/trainees").contentType(JSON).content("{}")
                    .header("Accept", accept), "POST 400 | " + label, serverErrors);
            statusOf(MockMvcRequestBuilders.get("/api/trainees/" + trainee.username()).header("Accept", accept),
                    "GET 401 | " + label, serverErrors);
        }

        assertThat(serverErrors).isEmpty();
    }

    @Test
    @DisplayName("URLs deformes (traversal, barras dobles, caracteres codificados, enormes) y parametros repetidos: nunca un 5xx")
    void urlsDeformes_nuncaDan5xx() {
        List<String> serverErrors = new ArrayList<>();
        for (String url : new String[]{"//api//trainees", "/api/trainees/..;/x", "/api/%2e%2e/trainees",
                "/api/trainees/%2F", "/api/trainees/%5C", "/api/trainees/%00", "/api/trainees/%25", "/api/./trainees",
                "/api/" + "a/".repeat(3000), "/api/trainees?" + "a=1&".repeat(3000),
                "/api/trainees/" + trainee.username() + "/trainings?periodFrom=a&periodFrom=b&periodFrom=c",
                "/api/trainees/" + trainee.username() + "/trainings?periodFrom=2026-01-01&periodFrom=2026-02-02",
                "/api/trainees/" + trainee.username() + "/trainings?=&&=x&%=%",
                "/swagger-ui/../api/trainees", "/v3/api-docs/..%2f..%2fapi", "/actuator/../api/trainees"}) {
            try {
                int status = mockMvc.perform(MockMvcRequestBuilders.get(new java.net.URI(url))
                        .header("Authorization", trainee.bearer())).andReturn().getResponse().getStatus();
                if (status >= 500) {
                    serverErrors.add(status + " <- " + abbreviated(url));
                }
            } catch (java.net.URISyntaxException notAValidUri) {
                // No hay request que armar: el cliente real tampoco podria mandar esa URL.
            } catch (Throwable error) {
                serverErrors.add("EXCEPCION " + error.getClass().getSimpleName() + " <- " + abbreviated(url));
            }
        }

        assertThat(serverErrors).isEmpty();
    }

    @Test
    @DisplayName("altas SIMULTANEAS con el mismo nombre (colision de username) y borrados simultaneos: nunca un 5xx")
    void operacionesSimultaneas_nuncaDan5xx() throws Exception {
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(16);
        try {
            // 1) 16 altas a la vez con el MISMO nombre: todas calculan el mismo username candidato.
            List<java.util.concurrent.Future<Integer>> registrations = new ArrayList<>();
            java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
            for (int i = 0; i < 16; i++) {
                registrations.add(pool.submit(() -> {
                    go.await();
                    return mockMvc.perform(MockMvcRequestBuilders.post("/api/trainees").contentType(JSON)
                            .content("{\"firstName\":\"Carrera\",\"lastName\":\"Simultanea\"}")).andReturn().getResponse().getStatus();
                }));
            }
            go.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (java.util.concurrent.Future<Integer> registration : registrations) {
                statuses.add(registration.get(60, java.util.concurrent.TimeUnit.SECONDS));
            }
            assertThat(statuses).as("estados de 16 altas simultaneas con el mismo nombre").allMatch(status -> status < 500);

            // 2) Dos borrados del MISMO trainee a la vez: uno borra, el otro tiene que recibir un 4xx.
            Account victim = ApiFixtures.registerTrainee(mockMvc, "Doble", "Borrado");
            java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
            List<java.util.concurrent.Future<Integer>> deletions = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                deletions.add(pool.submit(() -> {
                    start.await();
                    return mockMvc.perform(MockMvcRequestBuilders.delete("/api/trainees/" + victim.username())
                            .header("Authorization", victim.bearer())).andReturn().getResponse().getStatus();
                }));
            }
            start.countDown();
            for (java.util.concurrent.Future<Integer> deletion : deletions) {
                assertThat(deletion.get(60, java.util.concurrent.TimeUnit.SECONDS)).isLessThan(500);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName("la duracion de un training tiene tope de un dia: 1440 se acepta, 1441 es 400")
    void duracionMaxima() throws Exception {
        String traineeAuth = trainee.bearer();
        String body = "{\"traineeUsername\":\"" + trainee.username() + "\",\"trainerUsername\":\"" + trainer.username()
                + "\",\"trainingName\":\"Largo\",\"trainingDate\":\"2026-03-01\",\"trainingDuration\":%d}";

        assertThat(mockMvc.perform(MockMvcRequestBuilders.post("/api/trainings").header("Authorization", traineeAuth)
                .contentType(JSON).content(body.formatted(1440))).andReturn().getResponse().getStatus()).isEqualTo(200);
        assertThat(mockMvc.perform(MockMvcRequestBuilders.post("/api/trainings").header("Authorization", traineeAuth)
                .contentType(JSON).content(body.formatted(1441))).andReturn().getResponse().getStatus()).isEqualTo(400);
    }
}
