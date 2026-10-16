package com.gymcrm.aspect;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marker annotation: puesta sobre un metodo de servicio, activa el logging de los valores de
 * sus parametros ANTES de ejecutarlo (advice {@code @Before} en LoggingAspect).
 * Es "marker" porque no tiene elementos: solo marca, no configura nada.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface EnableArgumentLogging {
}
