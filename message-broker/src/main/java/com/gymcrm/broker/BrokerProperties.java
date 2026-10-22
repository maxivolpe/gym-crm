package com.gymcrm.broker;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;

/**
 * Configuracion del broker ({@code gymcrm.broker.*}). Todo tiene un valor por defecto de desarrollo salvo el
 * password, que sale SIEMPRE de la variable de entorno {@code BROKER_PASSWORD} y nunca se commitea.
 *
 * @param name          nombre del broker (aparece en los logs)
 * @param host          direccion donde escucha. Por defecto solo la propia maquina; para aceptar otras maquinas
 *                      hay que pedirlo expresamente con {@code BROKER_BIND_HOST}
 * @param port          puerto OpenWire (el estandar de ActiveMQ es 61616). 0 elige uno libre (lo usan los tests)
 * @param persistent    si los mensajes se guardan en disco (KahaDB) y sobreviven a un reinicio del broker
 * @param dataDirectory carpeta del almacen en disco, relativa a donde se ejecuta el broker
 * @param queues        colas que se crean al arrancar, junto con su cola de mensajes muertos {@code DLQ.<cola>}
 * @param username      usuario que deben presentar los servicios al conectarse
 * @param password      password de ese usuario (obligatorio)
 * @param keepAlive     si el proceso se queda esperando hasta que lo detengan; los tests lo apagan
 */
@ConfigurationProperties(prefix = "gymcrm.broker")
public record BrokerProperties(
        @DefaultValue("gym-broker") String name,
        @DefaultValue("localhost") String host,
        @DefaultValue("61616") int port,
        @DefaultValue("true") boolean persistent,
        @DefaultValue("activemq-data") String dataDirectory,
        @DefaultValue("trainer-workload.updates") List<String> queues,
        @DefaultValue("gymcrm") String username,
        String password,
        @DefaultValue("true") boolean keepAlive) {

    /** Prefijo de la cola de mensajes muertos de cada cola: {@code trainer-workload.updates} -> {@code DLQ.trainer-workload.updates}. */
    public static final String DEAD_LETTER_PREFIX = "DLQ.";

    /** Tope de un mensaje en el cable: los avisos son JSON de pocos cientos de bytes, 1 MB sobra y frena abusos. */
    static final int MAX_FRAME_SIZE_BYTES = 1024 * 1024;

    public BrokerProperties {
        requireText(name, "gymcrm.broker.name");
        requireText(host, "gymcrm.broker.host");
        requireText(dataDirectory, "gymcrm.broker.data-directory");
        requireText(username, "gymcrm.broker.username");
        if (port < 0 || port > 65535) {
            throw new IllegalArgumentException("gymcrm.broker.port debe estar entre 0 y 65535 (llego " + port + ")");
        }
        if (queues == null || queues.isEmpty() || queues.stream().anyMatch(queue -> queue == null || queue.isBlank())) {
            throw new IllegalArgumentException("gymcrm.broker.queues necesita al menos una cola, sin nombres vacios");
        }
        // La comprobacion de "${" evita aceptar un placeholder sin resolver como si fuera el password real.
        if (password == null || password.isBlank() || password.startsWith("${")) {
            throw new IllegalArgumentException("Falta el password del broker: definir la variable de entorno "
                    + "BROKER_PASSWORD (gymcrm.broker.password)");
        }
        queues = List.copyOf(queues);
    }

    /** Direccion en la que escucha el broker, con el tope de tamano de mensaje. */
    public String connectorUri() {
        return "tcp://" + host + ":" + port + "?wireFormat.maxFrameSize=" + MAX_FRAME_SIZE_BYTES;
    }

    /** Nombre de la cola de mensajes muertos de {@code queue}. */
    public static String deadLetterQueue(String queue) {
        return DEAD_LETTER_PREFIX + queue;
    }

    private static void requireText(String value, String property) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(property + " no puede estar vacio");
        }
    }

    /** Sin el password: el toString por defecto de un record lo imprimiria en cualquier log. */
    @Override
    public String toString() {
        return "BrokerProperties[name=" + name + ", host=" + host + ", port=" + port + ", persistent=" + persistent
                + ", dataDirectory=" + dataDirectory + ", queues=" + queues + ", username=" + username
                + ", password=***, keepAlive=" + keepAlive + "]";
    }
}
