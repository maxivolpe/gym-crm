package com.gymcrm.aspect;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marker annotation: puesta sobre un metodo de servicio, activa la medicion y el logging de su
 * tiempo de ejecucion (advice {@code @Around} en LoggingAspect).
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface EnableExecutionTimeLogging {
}
