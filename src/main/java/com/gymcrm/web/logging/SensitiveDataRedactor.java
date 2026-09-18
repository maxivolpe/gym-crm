package com.gymcrm.web.logging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * Enmascara los campos sensibles de un cuerpo JSON antes de que {@link RequestResponseLoggingFilter}
 * lo escriba en el log (Notas 15/17.2: comprehensive logging, "does not contain sensitive data").
 * Nunca lanza: si el texto no es JSON valido (o esta vacio), lo devuelve tal cual, porque loguear
 * un body no-JSON sin tocar no es un riesgo de seguridad nuevo.
 *
 * <p>Solo afecta la COPIA que se escribe en el log: la respuesta real que recibe el cliente (por
 * ejemplo, el password generado al registrar un Trainee) no pasa por aca.</p>
 */
public final class SensitiveDataRedactor {

    private static final Set<String> SENSITIVE_FIELDS = Set.of("password", "newpassword", "oldpassword");
    private static final String MASK = "***";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private SensitiveDataRedactor() {
    }

    public static String redactJson(String json) {
        if (json == null || json.isBlank()) {
            return json;
        }
        try {
            JsonNode root = MAPPER.readTree(json);
            redact(root);
            return MAPPER.writeValueAsString(root);
        } catch (Exception e) {
            return json;
        }
    }

    private static void redact(JsonNode node) {
        if (node instanceof ObjectNode objectNode) {
            Iterator<Map.Entry<String, JsonNode>> fields = objectNode.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                if (SENSITIVE_FIELDS.contains(field.getKey().toLowerCase())) {
                    field.setValue(objectNode.textNode(MASK));
                } else {
                    redact(field.getValue());
                }
            }
        } else if (node.isArray()) {
            node.forEach(SensitiveDataRedactor::redact);
        }
    }
}
