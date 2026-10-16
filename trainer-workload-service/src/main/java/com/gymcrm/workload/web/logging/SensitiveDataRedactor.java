package com.gymcrm.workload.web.logging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Enmascara los datos sensibles de un request/response antes de que {@link RequestResponseLoggingFilter} los
 * escriba en el log ("does not contain sensitive data"). Hoy el contrato de este servicio no lleva ninguna
 * credencial en el cuerpo, pero un log nunca debe depender de eso: si manana se agrega un campo, o alguien manda
 * un token por donde no corresponde (por ejemplo {@code ?access_token=...} en la URL), no puede terminar escrito.
 *
 * <p>Falla CERRADO: si el cuerpo no es JSON valido no se puede saber que contiene, asi que NO se loguea (se
 * reemplaza por un marcador) en vez de devolverlo tal cual.</p>
 */
public final class SensitiveDataRedactor {

    static final String UNPARSEABLE_BODY = "[cuerpo omitido: no es JSON valido]";

    private static final Set<String> SENSITIVE_FIELDS = Set.of("password", "secret", "token", "access_token",
            "authorization");
    private static final Pattern SENSITIVE_QUERY_PARAM =
            Pattern.compile("(?i)(?<![\\w])(password|secret|access_token|token)=[^&]*");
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
