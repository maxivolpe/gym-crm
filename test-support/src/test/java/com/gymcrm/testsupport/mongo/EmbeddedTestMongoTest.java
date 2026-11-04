package com.gymcrm.testsupport.mongo;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import org.bson.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;

class EmbeddedTestMongoTest {

    @Test
    @DisplayName("el servidor atiende en el puerto de su URI y se apaga y vuelve a encender en el mismo puerto")
    void stopAndRestart_keepTheSamePort() {
        try (EmbeddedTestMongo mongo = EmbeddedTestMongo.start()) {
            int port = URI.create(mongo.uri("db").replace("mongodb://", "http://")).getPort();

            assertThat(accepts(port)).isTrue();
            mongo.stop();
            assertThat(accepts(port)).isFalse();
            mongo.restart();
            assertThat(accepts(port)).isTrue();
        }
    }

    @Test
    @DisplayName("la URI nombra la base pedida")
    void uri_namesTheDatabase() {
        try (EmbeddedTestMongo mongo = EmbeddedTestMongo.start()) {
            assertThat(mongo.uri("workload")).startsWith("mongodb://localhost:").endsWith("/workload");
        }
    }

    @Test
    @DisplayName("responde al saludo hello como un mongod real (lo usa el health de Mongo de Spring Boot)")
    void answersHello() {
        try (EmbeddedTestMongo mongo = EmbeddedTestMongo.start();
             MongoClient client = MongoClients.create(mongo.uri("db"))) {
            Document answer = client.getDatabase("db").runCommand(new Document("hello", 1));

            assertThat(answer.get("ok")).isIn(1, 1.0);
            assertThat(answer.getInteger("maxWireVersion")).isPositive();
        }
    }

    @Test
    @DisplayName("apagar dos veces o encender uno que ya esta encendido no falla")
    void stopAndRestart_areIdempotent() {
        try (EmbeddedTestMongo mongo = EmbeddedTestMongo.start()) {
            mongo.restart();
            mongo.stop();
            mongo.stop();
            mongo.restart();
            mongo.restart();
        }
    }

    private static boolean accepts(int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("localhost", port), 500);
            return true;
        } catch (IOException refused) {
            return false;
        }
    }
}
