package com.gymcrm.testsupport.logging;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Junta lo que la aplicacion escribe en su log mientras dura un escenario. Como la aplicacion corre dentro de la JVM del
 * test, un appender de Logback en el logger raiz ve TODO lo que loguea, y se puede afirmar que ningun password ni token
 * aparece y, tan importante como eso, que el log SI registra lo que paso: sin esto ultimo, "no hay passwords" seria una
 * afirmacion vacia, porque un log mudo tampoco los tiene.
 *
 * <p>No es {@code final} a proposito: los modulos de componente la declaran como bean de escenario ({@code @ScenarioScope}),
 * y Spring crea para eso un proxy de la clase.</p>
 */
public class LogCapture {

    /** Una linea de log ya formateada, con el MDC del hilo que la escribio (ahi viaja el id de transaccion). */
    public record Line(String level, String message, Map<String, String> mdc) {
    }

    private final Queue<Line> lines = new ConcurrentLinkedQueue<>();
    private final Appender appender = new Appender();

    /** Empieza a capturar. Hay que llamar a {@link #stop()} al terminar el escenario. */
    public void start() {
        Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        appender.setContext(root.getLoggerContext());
        appender.start();
        root.addAppender(appender);
    }

    public void stop() {
        ((Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME)).detachAppender(appender);
        appender.stop();
    }

    public List<Line> lines() {
        return List.copyOf(lines);
    }

    public List<String> messages() {
        return lines().stream().map(Line::message).toList();
    }

    /** Un appender que solo junta. Seguro entre hilos: Tomcat y los consumidores JMS loguean desde los suyos. */
    private final class Appender extends AppenderBase<ILoggingEvent> {

        @Override
        protected void append(ILoggingEvent event) {
            lines.add(new Line(event.getLevel().toString(), event.getFormattedMessage(),
                    Map.copyOf(event.getMDCPropertyMap())));
        }
    }
}
