package com.gymcrm.workload;

import com.gymcrm.workload.security.ServiceJwtProperties;
import com.gymcrm.workload.support.TestTokens;
import com.gymcrm.workload.support.WithEmbeddedMongo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Bombardea la API con entradas hostiles y exige que NINGUNA devuelva un 5xx (ni lance una excepcion sin
 * manejar, que en un servidor real seria un 500). El criterio del enunciado es que un error como un
 * NullPointerException nunca le llegue al usuario como "Internal Server Error": cada entrada mala tiene que
 * terminar en el 4xx que corresponde (400, 401, 403, 404, 405, 415...), con un mensaje claro.
 *
 * <p>Combina rutas raras, metodos no soportados, cabeceras Accept y de autenticacion mal formadas y URLs deformes. La
 * API es de solo lectura: el equivalente para los avisos (que entran por la cola) esta en
 * WorkloadMessageFuzzTest, donde ningun mensaje hostil puede hacer fallar al consumidor sin ir a la DLQ.</p>
 */
@WithEmbeddedMongo
@SpringBootTest
@AutoConfigureMockMvc
class NoServerErrorsFuzzTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ServiceJwtProperties properties;

    private TestTokens tokens;

    @BeforeEach
    void setUp() {
        tokens = TestTokens.from(properties);
    }

    /** Ejecuta el request y anota cualquier 5xx o excepcion sin manejar; devuelve el status (o -1 si exploto). */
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

    private static String abbreviated(String text) {
        return text.length() > 60 ? text.substring(0, 60) + "...(" + text.length() + " chars)" : text;
    }

    @Test
    @DisplayName("usernames, anios y meses raros en la URL: nunca un 5xx")
    void rutasRaras_nuncaDan5xx() {
        List<String> serverErrors = new ArrayList<>();
        List<String> usernames = List.of("%00", "..", "a b", "x".repeat(5000), "💥", ";jsessionid=1", "' OR 1=1",
                "<script>", "null", "John.Doe");
        List<String> numbers = List.of("0", "13", "-1", "abc", "1e1", "٣", "99999999999", "+5", " ", "01", "2026.5", "%");

        for (String username : usernames) {
            statusOf(MockMvcRequestBuilders.get("/api/trainer-workloads/{u}", username).with(tokens.asReader()),
                    "GET username=" + abbreviated(username), serverErrors);
            for (String number : numbers) {
                statusOf(MockMvcRequestBuilders.get("/api/trainer-workloads/{u}/years/{y}/months/{m}", username, "2026", number)
                                .with(tokens.asReader()),
                        "GET " + abbreviated(username) + " mes=" + number, serverErrors);
                statusOf(MockMvcRequestBuilders.get("/api/trainer-workloads/{u}/years/{y}/months/{m}", username, number, "10")
                                .with(tokens.asReader()),
                        "GET " + abbreviated(username) + " anio=" + number, serverErrors);
            }
        }

        assertThat(serverErrors).isEmpty();
    }

    @Test
    @DisplayName("todos los metodos HTTP sobre todas las rutas: nunca un 5xx")
    void metodosNoSoportados_nuncaDan5xx() {
        List<String> serverErrors = new ArrayList<>();
        for (String path : List.of("/api/trainer-workloads", "/api/trainer-workloads/John.Doe",
                "/api/trainer-workloads/John.Doe/years/2026/months/10", "/api/trainer-workloads/", "/api", "/")) {
            for (HttpMethod method : List.of(HttpMethod.GET, HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH,
                    HttpMethod.DELETE, HttpMethod.HEAD, HttpMethod.OPTIONS, HttpMethod.TRACE)) {
                statusOf(MockMvcRequestBuilders.request(method, path)
                                .with(TestTokens.bearer(tokens.valid("workload:read"))),
                        method + " " + path, serverErrors);
            }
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
            statusOf(MockMvcRequestBuilders.get("/api/trainer-workloads/Nadie.Existe").with(tokens.asReader())
                    .header("Accept", accept), "GET 404 | " + label, serverErrors);
            statusOf(MockMvcRequestBuilders.get("/api/trainer-workloads/John.Doe").header("Accept", accept),
                    "GET 401 | " + label, serverErrors);
            statusOf(MockMvcRequestBuilders.get("/api/trainer-workloads/John.Doe")
                    .with(TestTokens.bearer(tokens.valid("otro:scope"))).header("Accept", accept),
                    "GET 403 | " + label, serverErrors);
        }

        assertThat(serverErrors).isEmpty();
    }

    @Test
    @DisplayName("URLs deformes (traversal, barras dobles, caracteres codificados, enormes) y parametros repetidos: nunca un 5xx")
    void urlsDeformes_nuncaDan5xx() {
        List<String> serverErrors = new ArrayList<>();
        for (String url : new String[]{"//api//trainer-workloads", "/api/trainer-workloads/..;/x",
                "/api/%2e%2e/trainer-workloads", "/api/trainer-workloads/%2F", "/api/trainer-workloads/%5C",
                "/api/trainer-workloads/%00", "/api/trainer-workloads/%25", "/api/./trainer-workloads",
                "/api/" + "a/".repeat(3000), "/api/trainer-workloads?" + "a=1&".repeat(3000),
                "/api/trainer-workloads/John.Doe/years/2026/months/10?x=1&x=2", "/api/trainer-workloads/John.Doe?=&&=x&%=%",
                "/swagger-ui/../api/trainer-workloads", "/v3/api-docs/..%2f..%2fapi", "/actuator/../api/trainer-workloads"}) {
            try {
                int status = mockMvc.perform(MockMvcRequestBuilders.get(new java.net.URI(url))
                        .with(tokens.asReader())).andReturn().getResponse().getStatus();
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
    @DisplayName("cabeceras Authorization y X-Transaction-Id mal formadas: 401, nunca 5xx")
    void cabecerasMalFormadas_nuncaDan5xx() {
        List<String> serverErrors = new ArrayList<>();
        for (String authorization : new String[]{"Bearer", "Bearer ", "Bearer a b c", "bearer token", "Basic eHl6",
                "Bearer " + "a".repeat(20_000), "Bearer áéí💥", "Bearer a.b.c", "Bearer ..", "Digest x", "NTLM x"}) {
            int status = statusOf(MockMvcRequestBuilders.get("/api/trainer-workloads/John.Doe")
                            .header("Authorization", authorization), "Authorization: " + abbreviated(authorization),
                    serverErrors);
            assertThat(status).as("Authorization: " + abbreviated(authorization)).isEqualTo(401);
        }
        for (String transactionId : new String[]{"", " ", "a", "x".repeat(10_000), "💥💥💥💥💥💥💥💥", "a\nb\nc\nd\ne\nf\ng\nh",
                "../../", "${jndi:ldap://x}"}) {
            statusOf(MockMvcRequestBuilders.get("/api/trainer-workloads/John.Doe").with(tokens.asReader())
                    .header("X-Transaction-Id", transactionId), "GET X-Transaction-Id: " + abbreviated(transactionId),
                    serverErrors);
        }

        assertThat(serverErrors).isEmpty();
    }
}
