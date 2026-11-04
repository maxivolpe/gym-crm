package com.gymcrm.workload.component.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.regex.Pattern;

/**
 * El JSON del aviso que publica gym-crm, armado campo por campo: es el CONTRATO entre los dos servicios, asi que se
 * escribe aca con los nombres de siempre y no con las clases de este servicio. Un escenario de mensaje invalido parte de
 * un aviso valido y le saca o le cambia un campo.
 */
public final class Notices {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Pattern INTEGER = Pattern.compile("-?\\d{1,18}");

    private Notices() {
    }

    /** Un aviso completo y valido: {@code action} es {@code ADD} (se agendo un training) o {@code DELETE} (se cancelo). */
    public static ObjectNode notice(Trainer trainer, boolean active, String date, int minutes, String action) {
        ObjectNode notice = MAPPER.createObjectNode();
        notice.put("trainerUsername", trainer.username());
        notice.put("trainerFirstName", trainer.firstName());
        notice.put("trainerLastName", trainer.lastName());
        notice.put("isActive", active);
        notice.put("trainingDate", date);
        notice.put("trainingDuration", minutes);
        notice.put("actionType", action);
        return notice;
    }

    /**
     * Cambia el valor de un campo. {@code null}, {@code true}, {@code false} y los enteros (por ejemplo {@code -5}) viajan
     * como lo que son en JSON; cualquier otra cosa viaja como TEXTO (incluido el texto vacio). Se decide a mano y no
     * leyendo el valor como JSON porque Jackson lee {@code 2026-02-30} como el numero 2026 e ignora el resto.
     */
    public static ObjectNode withValue(ObjectNode notice, String field, String value) {
        if ("null".equals(value)) {
            notice.putNull(field);
        } else if ("true".equals(value) || "false".equals(value)) {
            notice.put(field, Boolean.parseBoolean(value));
        } else if (INTEGER.matcher(value).matches()) {
            notice.put(field, Long.parseLong(value));
        } else {
            notice.put(field, value);
        }
        return notice;
    }

    public static ObjectNode without(ObjectNode notice, String field) {
        notice.remove(field);
        return notice;
    }

    public static String toJson(ObjectNode notice) {
        return notice.toString();
    }
}
