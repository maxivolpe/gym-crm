package com.gymcrm.web.logging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Enmascara los datos sensibles de un request/response antes de que {@link RequestResponseLoggingFilter}
 * los escriba en el log (Notas 15/17.2: comprehensive logging, "does not contain sensitive data").
 *
 * <p>Falla CERRADO: si el cuerpo no es JSON valido no se puede saber que contiene, asi que NO se
 * loguea (se reemplaza por un marcador). Devolverlo tal cual filtraria justo el caso de un JSON
 * mal formado que igual trae un password, p. ej. {@code {"(password|newPassword|oldPassword|token)=": abc}}.</p>
 *
 * <p>Solo afecta la COPIA que se escribe en el log: la respuesta real que recibe el cliente (por
 * ejemplo, el password generado al registrar un Trainee) no pasa por aca.</p>
 */
public final class SensitiveDataRedactor {

    static final String UNPARSEABLE_BODY = "[cuerpo omitido: no es JSON valido]";

    // "token": el JWT que devuelven el alta de perfil y el login; un bearer token valido es una
    // credencial, tan sensible como un password. Se compara en minusculas.
    private static final Set<String> SENSITIVE_FIELDS = Set.of("password", "newpassword", "oldpassword", "token", "access_token");
    private static final Pattern SENSITIVE_QUERY_PARAM =
            Pattern.compile("(?i)(?<![\\w])(password|newPassword|oldPassword|access_token|token)=[^&]*");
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
        } catch (JsonProcessingException e) {
            return UNPARSEABLE_BODY;
        }
    }

    public static String redactQueryString(String query) {
        if (query == null || query.isBlank()) {
            return query;
        }
        return SENSITIVE_QUERY_PARAM.matcher(query).replaceAll("$1=" + MASK);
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
