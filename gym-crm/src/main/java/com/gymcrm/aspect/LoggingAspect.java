package com.gymcrm.aspect;

import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Locale;

/**
 * Aspecto transversal (cross-cutting) que agrega logging a los metodos marcados con las
 * anotaciones de este paquete, sin tocar el codigo de negocio.
 *
 * <p>Reglas del enunciado que cumple:</p>
 * <ul>
 *   <li>No inyecta ningun bean: solo usa la informacion del {@code JoinPoint}.</li>
 *   <li>No depende de ninguna clase de dominio ni de servicio: todo se loguea como
 *       {@code Object} via {@code toString()}, y los pointcuts se basan en anotaciones, no en
 *       tipos ni paquetes concretos.</li>
 *   <li>Define 3 metodos, uno por concern.</li>
 * </ul>
 *
 * <p>Como se activa: {@code @Aspect} lo marca como aspecto; {@code @Component} lo hace bean de
 * Spring; y la autoconfiguracion de spring-boot-starter-aop crea un proxy alrededor de cada
 * bean que tenga metodos marcados, y ese proxy es el que ejecuta estos advices.</p>
 */
@Aspect
@Component
public class LoggingAspect {

    private static final Logger LOGGER = LoggerFactory.getLogger(LoggingAspect.class);

    /**
     * ANTES de ejecutar un metodo anotado con {@link EnableArgumentLogging}: loguea el nombre del
     * metodo y sus argumentos.
     *
     * <p>{@code "@annotation(EnableArgumentLogging)"} es el pointcut: "cualquier ejecucion de un
     * metodo que lleve esa anotacion". {@code JoinPoint} representa esa ejecucion interceptada:
     * de ahi salen el nombre ({@code getSignature().getName()}) y los argumentos
     * ({@code getArgs()}). {@code Arrays.toString(...)} produce el formato {@code [a, b, c]}.</p>
     */
    @Before("@annotation(EnableArgumentLogging)")
    public void logMethodArguments(JoinPoint joinPoint) {
        String methodName = joinPoint.getSignature().getName();
        LOGGER.info("Method name: [{}], parameter(s): {}", methodName, Arrays.toString(joinPoint.getArgs()));
    }

    /**
     * DESPUES de que un metodo anotado con {@link EnableReturnValueLogging} retorna con exito:
     * loguea el nombre del metodo y el valor devuelto.
     *
     * <p>El atributo {@code returning = "result"} le dice a Spring que inyecte el valor de
     * retorno en el parametro {@code result}. Si el metodo lanza una excepcion, este advice no
     * corre.</p>
     */
    @AfterReturning(pointcut = "@annotation(EnableReturnValueLogging)", returning = "result")
    public void logMethodReturnValue(JoinPoint joinPoint, Object result) {
        String methodName = joinPoint.getSignature().getName();
        LOGGER.info("Method name: [{}], return value: {}", methodName, result);
    }

    /**
     * ALREDEDOR de un metodo anotado con {@link EnableExecutionTimeLogging}: mide cuanto tarda y
     * lo loguea en microsegundos.
     *
     * <p>{@code @Around} es el unico advice que envuelve la ejecucion: {@code proceed()} corre el
     * metodo real. Hay que devolver ese resultado (si no, se pierde el valor de retorno del
     * metodo) y propagar {@code Throwable}. El {@code finally} garantiza que el tiempo se loguee
     * aunque el metodo falle.</p>
     *
     * <p>{@code System.nanoTime()} es un reloj monotono para medir intervalos. La diferencia
     * esta en nanosegundos; dividida por 1000.0 da microsegundos, con un decimal.
     * {@code Locale.US} fuerza el punto como separador decimal.</p>
     */
    @Around("@annotation(EnableExecutionTimeLogging)")
    public Object logMethodExecutionTime(ProceedingJoinPoint proceedingJoinPoint) throws Throwable {
        long startNanos = System.nanoTime();
        try {
            return proceedingJoinPoint.proceed();
        } finally {
            long elapsedNanos = System.nanoTime() - startNanos;
            double micros = elapsedNanos / 1000.0;
            String methodName = proceedingJoinPoint.getSignature().getName();
            LOGGER.info("Method name: [{}], execution time = {}µs",
                    methodName, String.format(Locale.US, "%.1f", micros));
        }
    }
}
