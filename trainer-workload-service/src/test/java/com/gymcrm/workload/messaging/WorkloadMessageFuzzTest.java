package com.gymcrm.workload.messaging;

import jakarta.jms.JMSException;
import jakarta.validation.Validation;
import org.apache.activemq.command.ActiveMQBytesMessage;
import org.apache.activemq.command.ActiveMQMapMessage;
import org.apache.activemq.command.ActiveMQTextMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * El equivalente, para los avisos que entran por la COLA, de lo que NoServerErrorsFuzzTest hace con la API HTTP: se
 * bombardea el conversor con mensajes hostiles y se exige que NINGUNO lo haga lanzar una excepcion. Cada mensaje tiene
 * que terminar en uno de dos resultados con destino claro: un aviso {@code Valid} que se aplica, o un {@code Invalid} que
 * va a la cola de mensajes muertos. Una excepcion en cambio haria que el broker reintente un mensaje que nunca se va a
 * poder leer (un "poison message"), hasta agotar los reintentos.
 */
class WorkloadMessageFuzzTest {

    private static final Map<String, String> VALID_FIELDS = new LinkedHashMap<>();

    static {
        VALID_FIELDS.put("trainerUsername", "\"Fuzz.Trainer\"");
        VALID_FIELDS.put("trainerFirstName", "\"Fuzz\"");
        VALID_FIELDS.put("trainerLastName", "\"Trainer\"");
        VALID_FIELDS.put("isActive", "true");
        VALID_FIELDS.put("trainingDate", "\"2026-10-16\"");
        VALID_FIELDS.put("trainingDuration", "60");
        VALID_FIELDS.put("actionType", "\"ADD\"");
    }

    /** Valores JSON "crudos" (ya con sus comillas si son texto) que ningun campo deberia hacer reventar. */
    private static final List<String> HOSTILE_VALUES = List.of(
            "null", "\"\"", "\"   \"", "0", "-1", "1", "2147483647", "2147483648", "9223372036854775808",
            "1.5", "1e999", "-0", "true", "false", "[]", "{}", "[1,2,3]", "{\"a\":1}",
            "\"" + "x".repeat(100_000) + "\"", "\"\\u0000\"", "\"💥\"", "\"' OR 1=1 --\"",
            "\"<script>alert(1)</script>\"", "\"../../etc/passwd\"", "\"2026-02-30\"", "\"0000-00-00\"",
            "\"+999999999-12-31\"", "\"-999999999-01-01\"", "\"10/16/2026\"", "20261016", "[2026,10,16]",
            "\"add\"", "\"ADD \"", "\"60\"", "\"%s%s%s\"", "\"${jndi:ldap://x/a}\"", "\"NaN\"", "\"\\n\\r\"");

    private static final List<String> BROKEN_BODIES = List.of(
            "", " ", "null", "[]", "[{}]", "{}", "123", "\"text\"", "true", "{", "}", "{\"a\":", "\u0000",
            "{\"trainerUsername\":\"a\",\"trainerUsername\":\"b\"}", "[".repeat(5000), "{\"a\":".repeat(2000),
            "{\"trainerUsername\":\"" + "é".repeat(300_000) + "\"}", "<xml/>", "trainerUsername=a&actionType=ADD");

    private static final List<String> HOSTILE_TYPE_IDS = List.of(
            "", " ", "workloadUpdate ", "WORKLOADUPDATE", "workloadUpdate\nINFO linea inventada", "x".repeat(10_000),
            "💥", "java.lang.Runtime", "com.gymcrm.workload.dto.WorkloadUpdateRequest", "${jndi:ldap://x}");

    private final WorkloadMessageConverter converter = new WorkloadMessagingConfig().workloadMessageConverter(
            Jackson2ObjectMapperBuilder.json().build(), Validation.buildDefaultValidatorFactory().getValidator());

    private static String bodyWith(String field, String rawValue) {
        StringBuilder json = new StringBuilder("{");
        VALID_FIELDS.forEach((name, value) -> {
            if (json.length() > 1) {
                json.append(',');
            }
            json.append('"').append(name).append("\":").append(name.equals(field) ? rawValue : value);
        });
        return json.append('}').toString();
    }

    private static String abbreviated(String text) {
        return text.length() > 60 ? text.substring(0, 60) + "...(" + text.length() + " chars)" : text;
    }

    private static ActiveMQTextMessage text(String body, String type) throws JMSException {
        ActiveMQTextMessage message = new ActiveMQTextMessage();
        message.setText(body);
        if (type != null) {
            message.setStringProperty("_type", type);
        }
        return message;
    }

    /** Convierte y verifica el contrato: nunca lanza, y siempre devuelve un resultado con destino. Devuelve el resultado. */
    private InboundWorkloadMessage convert(jakarta.jms.Message message, String label, List<String> problems) {
        try {
            Object result = converter.fromMessage(message);
            if (result instanceof InboundWorkloadMessage.Invalid invalid) {
                if (invalid.reason() == null || invalid.reason().contains("\n") || invalid.reason().contains("\r")
                        || invalid.reason().length() > 400) {
                    problems.add("MOTIVO NO APTO <- " + label);
                }
                return invalid;
            }
            if (result instanceof InboundWorkloadMessage.Valid valid) {
                if (valid.request().trainingDuration() < 1 || valid.request().trainingDuration() > 1440
                        || valid.request().trainerUsername().isBlank() || valid.request().actionType() == null) {
                    problems.add("VALIDO PERO CON DATOS INVALIDOS <- " + label);
                }
                return valid;
            }
            problems.add("RESULTADO INESPERADO " + result + " <- " + label);
        } catch (Throwable error) {
            problems.add("EXCEPCION " + error.getClass().getSimpleName() + " <- " + label);
        }
        return null;
    }

    @Test
    @DisplayName("cada campo del aviso, con cada valor hostil: nunca una excepcion")
    void camposHostiles_nuncaLanzan() throws Exception {
        List<String> problems = new ArrayList<>();
        int messages = 0;
        for (String field : VALID_FIELDS.keySet()) {
            for (String hostile : HOSTILE_VALUES) {
                convert(text(bodyWith(field, hostile), "workloadUpdate"), field + " = " + abbreviated(hostile), problems);
                messages++;
            }
        }

        assertThat(messages).isGreaterThan(250);
        assertThat(problems).isEmpty();
    }

    @Test
    @DisplayName("cuerpos rotos, vacios o de otro formato: siempre Invalid (nunca una excepcion, nunca Valid)")
    void cuerposRotos_siempreInvalidos() throws Exception {
        List<String> problems = new ArrayList<>();
        for (String body : BROKEN_BODIES) {
            InboundWorkloadMessage result = convert(text(body, "workloadUpdate"), "cuerpo " + abbreviated(body), problems);
            assertThat(result).as("cuerpo " + abbreviated(body)).isInstanceOf(InboundWorkloadMessage.Invalid.class);
        }

        assertThat(problems).isEmpty();
    }

    @Test
    @DisplayName("identificadores de tipo hostiles (o ausente): siempre Invalid, y nunca se instancia una clase por su nombre")
    void tiposHostiles_siempreInvalidos() throws Exception {
        List<String> problems = new ArrayList<>();
        String validBody = bodyWith("none", "0");
        for (String type : HOSTILE_TYPE_IDS) {
            InboundWorkloadMessage result = convert(text(validBody, type), "_type=" + abbreviated(type), problems);
            assertThat(result).as("_type=" + abbreviated(type)).isInstanceOf(InboundWorkloadMessage.Invalid.class);
        }
        InboundWorkloadMessage withoutType = convert(text(validBody, null), "sin _type", problems);
        assertThat(withoutType).isInstanceOf(InboundWorkloadMessage.Invalid.class);

        assertThat(problems).isEmpty();
    }

    @Test
    @DisplayName("mensajes que no son de texto (bytes, mapa, objeto) o vacios: nunca una excepcion")
    void otrosTiposDeMensaje_nuncaLanzan() throws Exception {
        List<String> problems = new ArrayList<>();
        ActiveMQBytesMessage bytes = new ActiveMQBytesMessage();
        bytes.writeBytes(new byte[]{0, 1, 2, (byte) 0xFF, (byte) 0xFE});
        bytes.setStringProperty("_type", "workloadUpdate");
        bytes.reset();
        convert(bytes, "BytesMessage binario", problems);
        ActiveMQMapMessage map = new ActiveMQMapMessage();
        map.setString("trainerUsername", "x");
        map.setStringProperty("_type", "workloadUpdate");
        convert(map, "MapMessage", problems);
        convert(new ActiveMQTextMessage(), "TextMessage sin texto ni tipo", problems);

        assertThat(problems).isEmpty();
    }

    @Test
    @DisplayName("un aviso bien formado sigue siendo Valid entre tanto caso hostil (el fuzz no rechaza todo)")
    void elCasoBueno_sigueSiendoValido() throws Exception {
        List<String> problems = new ArrayList<>();

        InboundWorkloadMessage result = convert(text(bodyWith("none", "0"), "workloadUpdate"), "valido", problems);

        assertThat(result).isInstanceOf(InboundWorkloadMessage.Valid.class);
        assertThat(problems).isEmpty();
    }
}
