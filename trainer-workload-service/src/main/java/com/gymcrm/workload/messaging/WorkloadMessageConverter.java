package com.gymcrm.workload.messaging;

import com.gymcrm.workload.dto.WorkloadUpdateRequest;
import jakarta.jms.JMSException;
import jakarta.jms.Message;
import jakarta.jms.Session;
import jakarta.jms.TextMessage;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.jms.support.converter.MappingJackson2MessageConverter;
import org.springframework.jms.support.converter.MessageConversionException;
import org.springframework.jms.support.converter.MessageConverter;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Convierte el mensaje de la cola en un {@link InboundWorkloadMessage}. El JSON lo lee el convertidor de Spring
 * ({@link MappingJackson2MessageConverter}, con el identificador logico {@code workloadUpdate} asociado a
 * {@link WorkloadUpdateRequest}) y despues se VALIDA con las mismas reglas del DTO (campos obligatorios, duracion de 1 a
 * 1440, etc.): "falta informacion requerida" es justo el caso que el enunciado manda a la cola de mensajes muertos.
 *
 * <p>Nunca lanza por un contenido malo: lo devuelve como {@link InboundWorkloadMessage.Invalid}, con el cuerpo original
 * y el motivo. El motivo nombra los campos o el error de formato, nunca los valores recibidos, y no tiene saltos de
 * linea (termina escrito en logs y en una propiedad del mensaje).</p>
 */
public class WorkloadMessageConverter implements MessageConverter {

    /** Propiedades del mensaje original que se conservan al mandarlo a la cola de mensajes muertos. */
    static final List<String> PRESERVED_PROPERTIES = List.of("_type", "JMSXGroupID", "transactionId");

    private static final int MAX_REASON_LENGTH = 300;

    private final MappingJackson2MessageConverter json;
    private final Validator validator;

    public WorkloadMessageConverter(MappingJackson2MessageConverter json, Validator validator) {
        this.json = json;
        this.validator = validator;
    }

    /** Solo para completar el contrato de {@link MessageConverter}: este servicio consume avisos, no los publica. */
    @Override
    public Message toMessage(Object object, Session session) throws JMSException, MessageConversionException {
        return json.toMessage(object, session);
    }

    @Override
    public Object fromMessage(Message message) throws JMSException {
        String rawBody = message instanceof TextMessage text ? text.getText() : null;
        Map<String, String> properties = preservedProperties(message);

        // El tipo se exige ANTES de leer. El convertidor de Spring, si el identificador no esta en su tabla, lo toma como el
        // NOMBRE DE UNA CLASE y la instancia: quien publique en la cola elegiria que clase del classpath se construye.
        // Solo se acepta el identificador logico acordado con gym-crm.
        String type = properties.get(WorkloadMessagingConfig.TYPE_ID_PROPERTY);
        if (!WorkloadMessagingConfig.WORKLOAD_TYPE_ID.equals(type)) {
            return new InboundWorkloadMessage.Invalid(rawBody, type == null
                    ? "El mensaje no trae la propiedad " + WorkloadMessagingConfig.TYPE_ID_PROPERTY
                    : "Tipo de mensaje no soportado: " + printable(type), properties);
        }

        Object payload;
        try {
            payload = json.fromMessage(message);
        } catch (RuntimeException unreadable) {
            // MessageConversionException (JSON roto, sin tipo, campo ilegible) o IllegalArgumentException (un tipo de mensaje
            // que no es texto ni bytes): leer es una funcion del contenido, asi que si falla una vez fallaria siempre.
            return new InboundWorkloadMessage.Invalid(rawBody,
                    "No se pudo leer el mensaje como un aviso de workload: " + describe(unreadable), properties);
        }
        if (!(payload instanceof WorkloadUpdateRequest request)) {
            return new InboundWorkloadMessage.Invalid(rawBody, "El mensaje no trae un aviso de workload", properties);
        }

        Set<ConstraintViolation<WorkloadUpdateRequest>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            Set<String> fields = new TreeSet<>();
            violations.forEach(violation -> fields.add(violation.getPropertyPath() + " " + violation.getMessage()));
            return new InboundWorkloadMessage.Invalid(rawBody,
                    "Falta informacion requerida o es invalida: " + String.join("; ", fields), properties);
        }
        return new InboundWorkloadMessage.Valid(request);
    }

    private static Map<String, String> preservedProperties(Message message) throws JMSException {
        Map<String, String> properties = new LinkedHashMap<>();
        for (String name : PRESERVED_PROPERTIES) {
            if (message.propertyExists(name)) {
                String value = message.getStringProperty(name);
                if (value != null) {
                    properties.put(name, value);
                }
            }
        }
        return properties;
    }

    /** Un valor recibido, apto para un motivo: sin caracteres de control (no falsifica lineas de log) y acotado. */
    private static String printable(String value) {
        String clean = value.replaceAll("\\p{Cntrl}", " ").trim();
        return clean.length() <= 60 ? clean : clean.substring(0, 60) + "...";
    }

    /** Causa de fondo en una sola linea y acotada, sin el fragmento del contenido que Jackson suele citar. */
    private static String describe(Throwable failure) {
        Throwable root = failure;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String text = root.getClass().getSimpleName() + ": " + root.getMessage();
        // Jackson agrega "at [Source: ...]" con un recorte del cuerpo recibido: se descarta.
        int source = text.indexOf(" at [Source");
        if (source >= 0) {
            text = text.substring(0, source);
        }
        text = text.replaceAll("\\s+", " ").trim();
        return text.length() <= MAX_REASON_LENGTH ? text : text.substring(0, MAX_REASON_LENGTH) + "...";
    }
}
