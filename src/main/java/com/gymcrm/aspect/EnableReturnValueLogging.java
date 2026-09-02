package com.gymcrm.aspect;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marker annotation: puesta sobre un metodo de servicio, activa el logging de su valor de
 * retorno DESPUES de ejecutarlo con exito (advice {@code @AfterReturning} en LoggingAspect).
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface EnableReturnValueLogging {
}
