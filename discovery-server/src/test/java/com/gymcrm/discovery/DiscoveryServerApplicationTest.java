package com.gymcrm.discovery;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Prueba el servidor Eureka levantado de verdad (puerto aleatorio), hablandole con el mismo
 * protocolo REST que usan los clientes de Spring Cloud: alta de una instancia y consulta del
 * registro. Cada test usa un nombre de aplicacion propio, asi que no dependen del orden.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DiscoveryServerApplicationTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    private TestRestTemplate http;

    @Test
    @DisplayName("el servidor arranca y su health responde UP")
    void health_esUp() throws Exception {
        ResponseEntity<String> response = http.getForEntity("/actuator/health", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(JSON.readTree(response.getBody()).get("status").asText()).isEqualTo("UP");
    }

    @Test
    @DisplayName("un servicio que se registra aparece en el registro con su nombre y su estado")
    void registro_unServicioRegistradoSeEncuentraPorNombre() throws Exception {
        String app = "SVC-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        ResponseEntity<Void> registration = http.postForEntity("/eureka/apps/" + app,
                new HttpEntity<>(instanceJson(app, 9999), jsonHeaders()), Void.class);
        assertThat(registration.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        ResponseEntity<String> lookup = http.exchange("/eureka/apps/" + app,
                HttpMethod.GET, new HttpEntity<>(jsonHeaders()), String.class);
        assertThat(lookup.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode instance = JSON.readTree(lookup.getBody()).path("application").path("instance").get(0);
        assertThat(instance.path("app").asText()).isEqualTo(app);
        assertThat(instance.path("status").asText()).isEqualTo("UP");
        assertThat(instance.path("port").path("$").asInt()).isEqualTo(9999);
    }

    @Test
    @DisplayName("consultar un servicio que nunca se registro responde 404")
    void registro_servicioDesconocido_devuelve404() {
        ResponseEntity<String> lookup = http.exchange("/eureka/apps/NO-EXISTE-" + UUID.randomUUID(),
                HttpMethod.GET, new HttpEntity<>(jsonHeaders()), String.class);

        assertThat(lookup.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("el listado completo del registro es consultable en JSON")
    void registro_listadoCompletoEsJson() throws Exception {
        ResponseEntity<String> all = http.exchange("/eureka/apps",
                HttpMethod.GET, new HttpEntity<>(jsonHeaders()), String.class);

        assertThat(all.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(JSON.readTree(all.getBody()).has("applications")).isTrue();
    }

    private static HttpHeaders jsonHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
        return headers;
    }

    /** Cuerpo minimo que acepta Eureka para dar de alta una instancia. */
    private static String instanceJson(String app, int port) {
        return """
                {"instance": {
                    "instanceId": "%s:%d",
                    "hostName": "localhost",
                    "app": "%s",
                    "ipAddr": "127.0.0.1",
                    "vipAddress": "%s",
                    "status": "UP",
                    "port": {"$": %d, "@enabled": "true"},
                    "dataCenterInfo": {
                        "@class": "com.netflix.appinfo.InstanceInfo$DefaultDataCenterInfo",
                        "name": "MyOwn"}
                }}""".formatted(app, port, app, app, port);
    }
}
