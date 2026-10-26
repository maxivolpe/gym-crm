package com.gymcrm.workload.support;

import org.springframework.test.context.ContextConfiguration;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Le da a un test de Spring (con la aplicacion completa) una base MongoDB real dentro de la JVM: apunta
 * {@code spring.data.mongodb.uri} a una base nueva y exclusiva de ese contexto, dentro de un servidor que se levanta una
 * sola vez para todo el build de tests (ver {@link EmbeddedMongoInitializer}). Reemplaza a la base H2 en memoria que cada
 * test de contexto configuraba antes (la persistencia ya no es JPA).
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@ContextConfiguration(initializers = EmbeddedMongoInitializer.class)
public @interface WithEmbeddedMongo {
}
