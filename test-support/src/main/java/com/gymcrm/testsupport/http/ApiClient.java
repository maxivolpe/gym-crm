package com.gymcrm.testsupport.http;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Cliente HTTP de los tests: el del JDK (soporta PATCH, a diferencia del {@code HttpURLConnection} que usa por defecto
 * {@code TestRestTemplate}) detras de una API fluida, y sin lanzar excepciones por status. Uso:
 *
 * <pre>{@code
 * ApiResponse response = api.post("/api/trainees").json("{\"firstName\":\"Ana\"}").send();
 * ApiResponse mine = api.get("/api/trainees/Ana.Lopez").bearer(token).send();
 * }</pre>
 */
public final class ApiClient {

    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

    // HTTP/1.1 fijo: el JDK intentaria subir a HTTP/2 por texto plano y Tomcat no lo ofrece.
    private final HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    private final String baseUrl;

    /** @param baseUrl direccion del servicio sin barra final, p. ej. {@code http://localhost:8080} */
    public ApiClient(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public Request get(String path) {
        return request("GET", path);
    }

    public Request post(String path) {
        return request("POST", path);
    }

    public Request put(String path) {
        return request("PUT", path);
    }

    public Request patch(String path) {
        return request("PATCH", path);
    }

    public Request delete(String path) {
        return request("DELETE", path);
    }

    /** Un pedido con el metodo que se quiera (el escenario lo elige por nombre: GET, POST, PATCH...). */
    public Request request(String method, String path) {
        return new Request(method, path);
    }

    /** Un pedido en construccion; {@link #send()} lo ejecuta. */
    public final class Request {

        private final String method;
        private final String path;
        private final Map<String, String> headers = new LinkedHashMap<>();
        private String body;

        private Request(String method, String path) {
            this.method = method;
            this.path = path;
        }

        public Request header(String name, String value) {
            headers.put(name, value);
            return this;
        }

        /** Cabecera {@code Authorization: Bearer <token>}. */
        public Request bearer(String token) {
            return header("Authorization", "Bearer " + token);
        }

        /** Cuerpo JSON ya armado, con su Content-Type. */
        public Request json(String json) {
            return body(json).header("Content-Type", "application/json");
        }

        /** Cuerpo tal cual, sin Content-Type: sirve para probar tipos de contenido que el servicio no acepta. */
        public Request body(String raw) {
            this.body = raw;
            return this;
        }

        public ApiResponse send() {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(REQUEST_TIMEOUT);
            headers.forEach(builder::header);
            HttpRequest.BodyPublisher publisher = body == null
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8);
            try {
                HttpResponse<String> response = http.send(builder.method(method, publisher).build(),
                        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                return new ApiResponse(response.statusCode(), response.headers(), response.body());
            } catch (IOException e) {
                throw new IllegalStateException(method + " " + path + " no llego al servicio: " + e, e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(method + " " + path + " fue interrumpido", e);
            }
        }
    }
}
