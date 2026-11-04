package com.gymcrm.testsupport.http;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** El cliente HTTP contra un servidor del JDK: metodos (incluido PATCH), cabeceras, cuerpo y status de error. */
class ApiClientTest {

    private static HttpServer server;
    private static ApiClient api;

    @BeforeAll
    static void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        // Devuelve como JSON lo que recibio: metodo, camino, Authorization y cuerpo.
        server.createContext("/echo", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String authorization = exchange.getRequestHeaders().getFirst("Authorization");
            String answer = "{\"method\":\"" + exchange.getRequestMethod() + "\",\"path\":\""
                    + exchange.getRequestURI().getPath() + "\",\"authorization\":\"" + authorization + "\",\"body\":\""
                    + body.replace("\"", "'") + "\"}";
            byte[] bytes = answer.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("X-Transaction-Id", "abc-123");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.createContext("/boom", exchange -> {
            byte[] bytes = "{\"status\":503}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(503, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        api = new ApiClient("http://localhost:" + server.getAddress().getPort());
    }

    @AfterAll
    static void stopServer() {
        server.stop(0);
    }

    @Test
    void cada_metodo_http_llega_con_su_nombre_incluido_patch() {
        assertThat(api.get("/echo").send().<String>json("$.method")).isEqualTo("GET");
        assertThat(api.post("/echo").send().<String>json("$.method")).isEqualTo("POST");
        assertThat(api.put("/echo").send().<String>json("$.method")).isEqualTo("PUT");
        assertThat(api.patch("/echo").send().<String>json("$.method")).isEqualTo("PATCH");
        assertThat(api.delete("/echo").send().<String>json("$.method")).isEqualTo("DELETE");
    }

    @Test
    void manda_el_cuerpo_json_y_el_token_bearer() {
        ApiResponse response = api.post("/echo").json("{\"a\":1}").bearer("tok").send();

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.<String>json("$.body")).isEqualTo("{'a':1}");
        assertThat(response.<String>json("$.authorization")).isEqualTo("Bearer tok");
    }

    @Test
    void un_status_de_error_es_un_resultado_y_no_una_excepcion() {
        ApiResponse response = api.get("/boom").send();

        assertThat(response.status()).isEqualTo(503);
        assertThat(response.<Integer>json("$.status")).isEqualTo(503);
    }

    @Test
    void lee_cabeceras_sin_distinguir_mayusculas_y_distingue_las_que_no_vienen() {
        ApiResponse response = api.get("/echo").send();

        assertThat(response.header("x-transaction-id")).contains("abc-123");
        assertThat(response.header("X-No-Existe")).isEmpty();
    }

    @Test
    void hasJson_dice_si_el_campo_existe_y_es_falso_con_cuerpos_que_no_son_json() {
        ApiResponse response = api.get("/echo").send();

        assertThat(response.hasJson("$.method")).isTrue();
        assertThat(response.hasJson("$.no_existe")).isFalse();
        assertThat(new ApiResponse(500, response.headers(), "esto no es json").hasJson("$.method")).isFalse();
        assertThat(new ApiResponse(204, response.headers(), "").hasJson("$.method")).isFalse();
    }

    @Test
    void si_el_servicio_no_esta_el_error_dice_a_donde_se_intento_llegar() {
        ApiClient nobody = new ApiClient("http://localhost:1");

        assertThatThrownBy(() -> nobody.get("/echo").send())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("GET /echo");
    }
}
