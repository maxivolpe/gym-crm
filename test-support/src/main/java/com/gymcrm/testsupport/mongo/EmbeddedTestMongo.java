package com.gymcrm.testsupport.mongo;

import de.bwaldvogel.mongo.MongoServer;
import de.bwaldvogel.mongo.backend.memory.MemoryBackend;
import com.gymcrm.testsupport.net.FreePort;
import de.bwaldvogel.mongo.bson.Document;
import io.netty.channel.Channel;

import java.net.InetSocketAddress;

/**
 * Un servidor MongoDB dentro de la JVM del test (mongo-java-server): habla el protocolo real, asi que el driver y Spring
 * Data lo usan exactamente como a un mongod, pero nace en un puerto libre, vive en memoria y muere con el test. Sin
 * descargas, sin Docker y sin tocar la base de nadie: los tests quedan rapidos y repetibles en cualquier maquina.
 *
 * <p>Se puede <b>apagar y volver a encender en el MISMO puerto</b> ({@link #stop()} / {@link #restart()}): sirve para
 * probar que un servicio en marcha sobrevive a una caida de la base y se recupera solo cuando vuelve. La base vuelve
 * vacia: vive en memoria.</p>
 */
public final class EmbeddedTestMongo implements AutoCloseable {

    private final int port;
    private MongoServer server;

    private EmbeddedTestMongo(MongoServer server, int port) {
        this.server = server;
        this.port = port;
    }

    /** Levanta un servidor en un puerto libre (fuera del rango de las conexiones salientes, ver {@link FreePort}). */
    public static EmbeddedTestMongo start() {
        MongoServer server = new MongoServer(new HelloAwareBackend());
        int port = FreePort.next();
        server.bind(new InetSocketAddress("localhost", port));
        return new EmbeddedTestMongo(server, port);
    }

    /** URI de conexion a una base de este servidor; no cambia aunque se apague y se vuelva a encender. */
    public String uri(String database) {
        return "mongodb://localhost:" + port + "/" + database;
    }

    /** Apaga el servidor (lo que ve un servicio cuando la base se cae). Sin efecto si ya esta apagado. */
    public synchronized void stop() {
        if (server == null) {
            return;
        }
        server.shutdownNow();
        server = null;
    }

    /** Lo vuelve a levantar en el mismo puerto, sin datos. Sin efecto si ya esta encendido. */
    public synchronized void restart() {
        if (server == null) {
            MongoServer restarted = new MongoServer(new HelloAwareBackend());
            restarted.bind(new InetSocketAddress("localhost", port));
            server = restarted;
        }
    }

    @Override
    public void close() {
        stop();
    }

    /**
     * mongo-java-server solo conoce {@code isMaster}, el saludo viejo del protocolo; Spring Boot (y los drivers nuevos)
     * saludan con {@code hello}, que un mongod real responde igual. Sin esto el health de Mongo de Actuator fallaria SIEMPRE
     * contra este servidor y el servicio se reportaria DOWN con la base arriba. Se contesta {@code hello} con la respuesta de
     * {@code isMaster}: el mismo contenido que necesita quien pregunta.
     */
    private static final class HelloAwareBackend extends MemoryBackend {

        @Override
        public Document handleCommand(Channel channel, String database, String command, Document query) {
            return super.handleCommand(channel, database, "hello".equalsIgnoreCase(command) ? "isMaster" : command, query);
        }
    }
}
