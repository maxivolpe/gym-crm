package com.gymcrm.integration.platform;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Un servicio de la plataforma corriendo como PROCESO aparte: el {@code java -jar} del jar real, con sus variables de entorno
 * y su salida a un archivo de log. Es lo que distingue a un test de integracion de uno de componente: aca nadie reemplaza ni
 * simula nada del servicio, se prueba el mismo jar que se desplegaria.
 *
 * <p>Se puede apagar y volver a encender en el MISMO puerto ({@link #stop()} / {@link #start()}): asi un escenario hace caer
 * un servicio y comprueba que los demas se comportan como corresponde y que todo se recupera al volver. El log se conserva
 * entre reinicios (se va agregando), y los pasos lo leen para verificar, por ejemplo, que el id de una transaccion aparece
 * en los dos servicios.</p>
 */
public final class ServiceProcess {

    // Memoria acotada y compilador rapido: tres JVM de Spring Boot conviven con la del test, y lo que importa aca es
    // arrancar pronto, no el rendimiento sostenido.
    private static final List<String> JVM_OPTIONS = List.of("-Xmx384m", "-XX:TieredStopAtLevel=1");
    private static final Duration POLL = Duration.ofMillis(500);
    private static final Duration STOP_WAIT = Duration.ofSeconds(15);

    private final String name;
    private final Path jar;
    private final int port;
    private final boolean serversHttp;
    private final List<String> arguments;
    private final Map<String, String> environment;
    private final Path logFile;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private Process process;

    /**
     * @param serversHttp {@code true} si expone {@code /actuator/health} (se espera a que de UP); {@code false} si solo
     *                    abre un puerto TCP (el broker: se espera a que acepte conexiones)
     */
    public ServiceProcess(String name, Path jar, int port, boolean serversHttp, List<String> arguments,
                          Map<String, String> environment, Path logFile) {
        this.name = name;
        this.jar = jar;
        this.port = port;
        this.serversHttp = serversHttp;
        this.arguments = List.copyOf(arguments);
        this.environment = Map.copyOf(environment);
        this.logFile = logFile;
    }

    public synchronized boolean isRunning() {
        return process != null && process.isAlive();
    }

    /** Lanza el proceso (sin esperar a que este listo). Sin efecto si ya esta corriendo. */
    public synchronized void start() {
        if (isRunning()) {
            return;
        }
        List<String> command = new ArrayList<>();
        command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
        command.addAll(JVM_OPTIONS);
        command.add("-jar");
        command.add(jar.toAbsolutePath().toString());
        command.addAll(arguments);
        try {
            Files.createDirectories(logFile.getParent());
            ProcessBuilder builder = new ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.appendTo(logFile.toFile()));
            builder.environment().putAll(environment);
            process = builder.start();
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo lanzar " + name + " (" + jar + "): " + e, e);
        }
    }

    /** Espera a que el servicio este listo: health UP si es HTTP, puerto abierto si no. Falla con el final de su log. */
    public void awaitUp(Duration timeout) {
        Instant deadline = Instant.now().plus(timeout);
        while (Instant.now().isBefore(deadline)) {
            if (!isRunning()) {
                throw new IllegalStateException(name + " se detuvo al arrancar. Final de su log:\n" + tail(25));
            }
            if (isUp()) {
                return;
            }
            sleep(POLL);
        }
        throw new IllegalStateException(name + " no estuvo listo en " + timeout.toSeconds() + " s. Final de su log:\n" + tail(25));
    }

    /** {@code true} si el servicio responde como "sano" en este momento. */
    private boolean isUp() {
        return serversHttp ? healthIsUp() : portAccepts();
    }

    /** Lo detiene (lo que ve el resto de la plataforma cuando el servicio se cae). Sin efecto si ya esta detenido. */
    public synchronized void stop() {
        if (process == null) {
            return;
        }
        process.destroy();
        try {
            if (!process.waitFor(STOP_WAIT.toSeconds(), TimeUnit.SECONDS)) {
                process.destroyForcibly().waitFor();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
        }
        process = null;
    }

    /** Todo lo que el servicio escribio en su log desde que se lanzo por primera vez (sobrevive a los reinicios). */
    public String log() {
        try {
            // ISO-8859-1: lee cualquier byte sin fallar, y los ids y mensajes que se buscan son ASCII.
            return Files.exists(logFile) ? new String(Files.readAllBytes(logFile), StandardCharsets.ISO_8859_1) : "";
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo leer el log de " + name + ": " + e, e);
        }
    }

    private String tail(int lines) {
        String[] all = log().split("\\R");
        int from = Math.max(0, all.length - lines);
        return String.join("\n", Arrays.copyOfRange(all, from, all.length));
    }

    private boolean healthIsUp() {
        try {
            HttpResponse<String> response = http.send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/actuator/health"))
                            .timeout(Duration.ofSeconds(3)).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            return response.statusCode() == 200 && response.body().contains("\"status\":\"UP\"");
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private boolean portAccepts() {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("localhost", port), 500);
            return true;
        } catch (IOException refused) {
            return false;
        }
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
