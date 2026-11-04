package com.gymcrm.integration.platform;

import com.gymcrm.testsupport.http.ApiClient;
import com.gymcrm.testsupport.mongo.EmbeddedTestMongo;
import com.gymcrm.testsupport.net.FreePort;
import com.gymcrm.testsupport.queue.QueueProbe;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * La plataforma completa, corriendo de verdad: el jar de {@code message-broker} (ActiveMQ con sus mensajes en disco), el de
 * {@code trainer-workload-service} y el de {@code gym-crm}, cada uno en su proceso y hablandose por la cola, como en un
 * despliegue. Lo unico que no es un proceso aparte es MongoDB, que vive en la JVM del test (mongo-java-server): habla el
 * protocolo real, asi que el servicio lo usa exactamente como a un mongod, y no hace falta tener uno instalado.
 *
 * <p><b>Una sola vez por corrida.</b> Levantar tres aplicaciones de Spring Boot lleva decenas de segundos, asi que la
 * plataforma arranca con el primer escenario y la comparten todos. Los escenarios no se pisan porque cada uno usa sus propios
 * usuarios (ver {@code IntegrationWorld}); y los que tiran algo (un servicio, el broker, la base) lo dejan como lo
 * encontraron: {@link #restore()} vuelve a levantar lo que quedo caido antes del escenario siguiente.</p>
 *
 * <p>Los secretos (password del broker, secretos de los JWT) se generan al azar en cada corrida: nada de esto toca los de nadie.</p>
 */
public final class Platform {

    public static final String BROKER_USERNAME = "gymcrm";
    public static final String WORKLOAD_QUEUE = "trainer-workload.updates";
    public static final String DEAD_LETTER_QUEUE = "DLQ.trainer-workload.updates";

    private static final Duration STARTUP_TIMEOUT = Duration.ofSeconds(150);
    private static final String ALPHANUMERIC = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";

    // El primer escenario la levanta; si falla (faltan los jars, un puerto ocupado) todos los demas fallan al instante con
    // el mismo motivo, en vez de reintentar un arranque de minutos por escenario.
    private static Platform instance;
    private static IllegalStateException startupFailure;

    private final Path logs;
    private final EmbeddedTestMongo mongo = EmbeddedTestMongo.start();
    private final String brokerPassword = randomSecret(24);
    private final String serviceJwtSecret = randomSecret(48);
    private final String userJwtSecret = randomSecret(48);
    private final int brokerPort = freePort();
    private final ServiceProcess broker;
    private final ServiceProcess workload;
    private final ServiceProcess gym;
    private final ApiClient gymHttp;
    private final ApiClient workloadHttp;
    private final ServiceTokens tokens = new ServiceTokens(serviceJwtSecret);
    private final QueueProbe queue;
    // La segunda instancia solo existe en los escenarios de escalado.
    private ServiceProcess secondWorkload;
    private ApiClient secondWorkloadHttp;

    /** La plataforma de esta corrida; la levanta la primera vez que se pide. */
    public static synchronized Platform get() {
        if (startupFailure != null) {
            throw startupFailure;
        }
        if (instance == null) {
            try {
                Platform platform = new Platform();
                Runtime.getRuntime().addShutdownHook(new Thread(platform::shutdown, "platform-shutdown"));
                platform.startAll();
                instance = platform;
            } catch (RuntimeException failure) {
                startupFailure = new IllegalStateException("La plataforma no arranco: " + failure.getMessage(), failure);
                throw startupFailure;
            }
        }
        return instance;
    }

    private Platform() {
        this.logs = Path.of(System.getProperty("platform.logs", "target/platform-logs")).toAbsolutePath();
        deleteLogsOfPreviousRun(logs);
        Path brokerData = createTempDirectory("gym-broker-data-");
        int gymPort = freePort();
        int workloadPort = freePort();

        this.broker = new ServiceProcess("message-broker", jar("message-broker"), brokerPort, false,
                List.of("--gymcrm.broker.port=" + brokerPort),
                Map.of("BROKER_USERNAME", BROKER_USERNAME, "BROKER_PASSWORD", brokerPassword,
                        "BROKER_DATA_DIR", brokerData.toString()),
                logs.resolve("message-broker.log"));
        this.workload = workloadInstance("trainer-workload-service", workloadPort, "trainer-workload-1.log");
        this.gym = new ServiceProcess("gym-crm", jar("gym-crm"), gymPort, true,
                List.of("--server.port=" + gymPort, "--eureka.client.enabled=false"),
                Map.of("BROKER_URL", brokerUrl(), "BROKER_USERNAME", BROKER_USERNAME, "BROKER_PASSWORD", brokerPassword,
                        "JWT_SECRET", userJwtSecret),
                logs.resolve("gym-crm.log"));
        this.gymHttp = new ApiClient("http://localhost:" + gymPort);
        this.workloadHttp = new ApiClient("http://localhost:" + workloadPort);
        this.queue = new QueueProbe(brokerUrl(), BROKER_USERNAME, brokerPassword);
    }

    /** Un proceso de trainer-workload-service apuntando al broker y a la MongoDB de esta plataforma. */
    private ServiceProcess workloadInstance(String module, int port, String logName) {
        return new ServiceProcess(module, jar(module), port, true,
                List.of("--server.port=" + port, "--eureka.client.enabled=false"),
                Map.of("BROKER_URL", brokerUrl(), "BROKER_USERNAME", BROKER_USERNAME, "BROKER_PASSWORD", brokerPassword,
                        "SERVICE_JWT_SECRET", serviceJwtSecret, "MONGODB_URI", mongo.uri("integrationtests"),
                        // Una caida de la base de unos segundos tiene que dar tiempo a reintentar (la politica del perfil
                        // local es mas corta), y encontrar a Mongo, o declararlo caido, tiene que ser rapido.
                        "GYMCRM_WORKLOAD_MESSAGING_REDELIVERY_MAXIMUM_REDELIVERIES", "6",
                        "GYMCRM_WORKLOAD_MONGO_SERVER_SELECTION_TIMEOUT", "1s"),
                logs.resolve(logName));
    }

    // ---- arranque y parada ----

    private void startAll() {
        broker.start();
        broker.awaitUp(STARTUP_TIMEOUT);
        // Los dos servicios arrancan a la vez: son JVM independientes y esperarlos de a uno duplicaria el tiempo.
        workload.start();
        gym.start();
        CompletableFuture.allOf(
                CompletableFuture.runAsync(() -> workload.awaitUp(STARTUP_TIMEOUT)),
                CompletableFuture.runAsync(() -> gym.awaitUp(STARTUP_TIMEOUT))).join();
    }

    /**
     * Deja la plataforma como estaba al empezar: vuelve a encender lo que un escenario apago y apaga la segunda instancia del
     * servicio de horas. Espera a que todo este sano, asi el escenario siguiente nunca arranca con algo a medio levantar.
     */
    public void restore() {
        try {
            stopSecondWorkload();
            mongo.restart();
            if (!broker.isRunning()) {
                broker.start();
                broker.awaitUp(STARTUP_TIMEOUT);
            }
            workload.start();
            gym.start();
            CompletableFuture.allOf(
                    CompletableFuture.runAsync(() -> workload.awaitUp(STARTUP_TIMEOUT)),
                    CompletableFuture.runAsync(() -> gym.awaitUp(STARTUP_TIMEOUT))).join();
        } catch (RuntimeException failure) {
            markBroken(failure);
            throw failure;
        }
    }

    /**
     * Si la plataforma no se recupera, ningun escenario siguiente puede correr con ella: se anota y todos fallan AL INSTANTE con
     * este motivo (como si no hubiera arrancado), en vez de esperar cada uno su tiempo limite para descubrir lo mismo.
     */
    private static synchronized void markBroken(RuntimeException cause) {
        startupFailure = new IllegalStateException("La plataforma no se recupero al terminar un escenario, asi que los "
                + "siguientes no pueden correr: " + cause.getMessage(), cause);
    }

    /** Levanta una segunda instancia de trainer-workload-service sobre la MISMA cola y la MISMA base (escalado horizontal). */
    public synchronized void startSecondWorkload() {
        if (secondWorkload == null) {
            int port = freePort();
            secondWorkload = workloadInstance("trainer-workload-service", port, "trainer-workload-2.log");
            secondWorkloadHttp = new ApiClient("http://localhost:" + port);
        }
        secondWorkload.start();
        secondWorkload.awaitUp(STARTUP_TIMEOUT);
    }

    private synchronized void stopSecondWorkload() {
        if (secondWorkload != null) {
            secondWorkload.stop();
        }
    }

    private void shutdown() {
        stopSecondWorkload();
        gym.stop();
        workload.stop();
        broker.stop();
        queue.close();
        mongo.close();
    }

    // ---- lo que usan los escenarios ----

    public ServiceProcess broker() {
        return broker;
    }

    public ServiceProcess workload() {
        return workload;
    }

    public EmbeddedTestMongo mongo() {
        return mongo;
    }

    public ApiClient gymHttp() {
        return gymHttp;
    }

    public ApiClient workloadHttp() {
        return workloadHttp;
    }

    public synchronized ApiClient secondWorkloadHttp() {
        return secondWorkloadHttp;
    }

    public ServiceTokens tokens() {
        return tokens;
    }

    /** Los procesos de aplicacion, por el nombre con que se los conoce ({@code gym-crm}, {@code trainer-workload-service}, {@code message-broker}). */
    public ServiceProcess service(String name) {
        return switch (name) {
            case "gym-crm" -> gym;
            case "trainer-workload-service" -> workload;
            case "message-broker" -> broker;
            default -> throw new IllegalArgumentException("No hay un servicio llamado '" + name + "'");
        };
    }

    /** Todo lo que no debe aparecer en ningun log: la password del broker y los secretos con que se firman los JWT. */
    public List<String> secrets() {
        return List.of(brokerPassword, serviceJwtSecret, userJwtSecret);
    }

    public String brokerUrl() {
        return "tcp://localhost:" + brokerPort;
    }

    /** Sonda sobre el broker REAL: lee y publica en sus colas con las credenciales de la plataforma. */
    public QueueProbe queue() {
        return queue;
    }

    // ---- interno ----

    /** El jar ejecutable de un modulo hermano, o un error que dice como generarlo. */
    private static Path jar(String module) {
        Path root = Path.of(System.getProperty("platform.root", ".."));
        String version = System.getProperty("platform.version", "1.0-SNAPSHOT");
        Path jar = root.resolve(module).resolve("target").resolve(module + "-" + version + ".jar").normalize();
        if (!Files.isRegularFile(jar)) {
            throw new IllegalStateException("Falta " + jar.toAbsolutePath() + ". Los tests de integracion levantan los jars "
                    + "reales: generarlos con `mvn package -DskipTests` (o correr `mvn verify` desde la raiz, que los arma antes).");
        }
        return jar;
    }

    /** Fuera del rango de las conexiones salientes: un servicio que se apaga y se vuelve a encender recupera SU puerto. */
    private static int freePort() {
        return FreePort.next();
    }

    /** Los servicios AGREGAN a su log (se conserva entre reinicios de una corrida): cada corrida nueva empieza con los suyos vacios. */
    private static void deleteLogsOfPreviousRun(Path directory) {
        if (!Files.isDirectory(directory)) {
            return;
        }
        try (var files = Files.list(directory)) {
            for (Path file : files.filter(candidate -> candidate.toString().endsWith(".log")).toList()) {
                Files.delete(file);
            }
        } catch (IOException e) {
            throw new IllegalStateException("No se pudieron borrar los logs de la corrida anterior en " + directory, e);
        }
    }

    private static Path createTempDirectory(String prefix) {
        try {
            return Files.createTempDirectory(prefix);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo crear una carpeta temporal", e);
        }
    }

    private static String randomSecret(int length) {
        SecureRandom random = new SecureRandom();
        StringBuilder secret = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            secret.append(ALPHANUMERIC.charAt(random.nextInt(ALPHANUMERIC.length())));
        }
        return secret.toString();
    }
}
