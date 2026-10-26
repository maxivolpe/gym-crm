package com.gymcrm.workload.support;

import de.bwaldvogel.mongo.MongoServer;
import de.bwaldvogel.mongo.backend.memory.MemoryBackend;

import java.net.InetSocketAddress;

/**
 * Un servidor MongoDB dentro de la JVM del test (mongo-java-server): habla el protocolo real, asi que el driver y Spring
 * Data lo usan exactamente como a un mongod, pero nace en un puerto libre, vive en memoria y muere con el test. Sin
 * descargas, sin Docker y sin tocar la base de nadie: los tests quedan rapidos y repetibles en cualquier maquina.
 *
 * <p>Se puede apagar y volver a encender en el MISMO puerto ({@link #restart()}): sirve para probar que un servicio en
 * marcha sobrevive a una caida de la base y se recupera solo cuando vuelve (la base vuelve vacia: vive en memoria).</p>
 */
public final class EmbeddedTestMongo implements AutoCloseable {

    private MongoServer server;
    private final int port;

    private EmbeddedTestMongo(MongoServer server, int port) {
        this.server = server;
        this.port = port;
    }

    public static EmbeddedTestMongo start() {
        MongoServer server = new MongoServer(new MemoryBackend());
        InetSocketAddress address = server.bind();
        return new EmbeddedTestMongo(server, address.getPort());
    }

    /** URI de conexion a una base de este servidor (el puerto lo eligio el sistema operativo). */
    public String uri(String database) {
        return "mongodb://localhost:" + port + "/" + database;
    }

    /** Vuelve a levantar el servidor en el mismo puerto, despues de {@link #close()}. Arranca sin datos. */
    public synchronized void restart() {
        server = new MongoServer(new MemoryBackend());
        server.bind(new InetSocketAddress("localhost", port));
    }

    @Override
    public synchronized void close() {
        server.shutdownNow();
    }
}
