package com.gymcrm.workload.support;

import com.gymcrm.testsupport.mongo.EmbeddedTestMongo;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

import java.util.UUID;

/**
 * Inicializador de {@link WithEmbeddedMongo}. El servidor Mongo en memoria arranca la primera vez que un contexto lo
 * pide y se comparte en toda la JVM de los tests (levantar uno por clase seria lento); lo que NO se comparte es la base:
 * cada contexto recibe una de nombre unico, asi dos contextos distintos nunca ven los datos del otro.
 */
public class EmbeddedMongoInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static EmbeddedTestMongo shared;

    private static synchronized EmbeddedTestMongo shared() {
        if (shared == null) {
            shared = EmbeddedTestMongo.start();
            EmbeddedTestMongo server = shared;
            Runtime.getRuntime().addShutdownHook(new Thread(server::close, "embedded-mongo-shutdown"));
        }
        return shared;
    }

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        String database = "test_" + UUID.randomUUID().toString().replace("-", "");
        TestPropertyValues.of("spring.data.mongodb.uri=" + shared().uri(database)).applyTo(context);
    }
}
