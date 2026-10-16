package com.gymcrm.integration.workload;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

/**
 * Un trainer-workload-service FALSO: un servidor HTTP real (el de la JDK, sin librerias extra) que anota cada
 * request que recibe y responde segun un guion. Sirve para probar el cliente de verdad, con sockets, timeouts y
 * conexiones rechazadas, que un mock de Java no puede reproducir.
 */
public final class FakeWorkloadServer implements AutoCloseable {

    /** Lo que llego: metodo, ruta, cabeceras (nombres en minuscula) y cuerpo. */
    public record RecordedRequest(String method, String path, Map<String, String> headers, String body) {
        public String header(String name) {
            return headers.get(name.toLowerCase());
        }
    }

    /** Que hacer con un request: responder con un codigo (tras una demora opcional) o cortar la conexion. */
    public record Behavior(int status, Duration delay, boolean dropConnection) {
        public static Behavior status(int status) {
            return new Behavior(status, Duration.ZERO, false);
        }

        public static Behavior slow(Duration delay) {
            return new Behavior(200, delay, false);
        }

        public static Behavior drop() {
            return new Behavior(0, Duration.ZERO, true);
        }
    }

    private final HttpServer server;
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
    private final Queue<Behavior> script = new ConcurrentLinkedQueue<>();
    private volatile Behavior fallback = Behavior.status(200);

    private FakeWorkloadServer(HttpServer server) {
        this.server = server;
    }

    public static FakeWorkloadServer start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            FakeWorkloadServer fake = new FakeWorkloadServer(server);
            server.createContext("/", fake::handle);
            server.setExecutor(fake.executor);
            server.start();
            return fake;
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo levantar el servidor falso", e);
        }
    }

    public int port() {
        return server.getAddress().getPort();
    }

    public String url() {
        return "http://localhost:" + port();
    }

    public List<RecordedRequest> requests() {
        return List.copyOf(requests);
    }

    /** Responde con este codigo a todo lo que llegue, salvo lo que haya en el guion. */
    public void respondWith(int status) {
        fallback = Behavior.status(status);
    }

    /** Agrega comportamientos de un solo uso, que se consumen en orden antes de volver al comportamiento por defecto. */
    public void enqueue(Behavior... behaviors) {
        script.addAll(List.of(behaviors));
    }

    /** Vuelve al estado inicial: sin requests anotados, sin guion y respondiendo 200. */
    public void reset() {
        requests.clear();
        script.clear();
        fallback = Behavior.status(200);
    }

    private void handle(HttpExchange exchange) throws IOException {
        byte[] body = exchange.getRequestBody().readAllBytes();
        Map<String, String> headers = exchange.getRequestHeaders().entrySet().stream()
                .filter(entry -> !entry.getValue().isEmpty())
                .collect(Collectors.toMap(entry -> entry.getKey().toLowerCase(), entry -> entry.getValue().get(0),
                        (first, second) -> first));
        requests.add(new RecordedRequest(exchange.getRequestMethod(), exchange.getRequestURI().getPath(), headers,
                new String(body, StandardCharsets.UTF_8)));

        Behavior scripted = script.poll();
        Behavior behavior = scripted != null ? scripted : fallback;
        try {
            if (behavior.dropConnection()) {
                exchange.close();
                return;
            }
            if (!behavior.delay().isZero()) {
                Thread.sleep(behavior.delay().toMillis());
            }
            exchange.sendResponseHeaders(behavior.status(), -1);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException clientGone) {
            // El cliente ya se fue (p. ej. vencio su timeout de lectura): no hay a quien responderle.
        } finally {
            exchange.close();
        }
    }

    @Override
    public void close() {
        server.stop(0);
        executor.shutdownNow();
    }
}
