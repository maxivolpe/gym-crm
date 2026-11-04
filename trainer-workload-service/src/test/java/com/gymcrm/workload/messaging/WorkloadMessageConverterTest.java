package com.gymcrm.workload.messaging;

import com.gymcrm.workload.domain.ActionType;
import com.gymcrm.workload.dto.WorkloadUpdateRequest;
import jakarta.jms.Session;
import jakarta.validation.Validation;
import org.apache.activemq.command.ActiveMQObjectMessage;
import org.apache.activemq.command.ActiveMQTextMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.jms.support.converter.MappingJackson2MessageConverter;
import org.springframework.jms.support.converter.MessageType;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Que hace el conversor con cada tipo de mensaje que puede llegar a la cola: lo bueno pasa a ser un aviso, y lo malo
 * (JSON roto, sin tipo, con informacion requerida ausente) pasa a ser un {@code Invalid} con el motivo, sin lanzar nada.
 */
class WorkloadMessageConverterTest {

    private static final String VALID_BODY = """
            {"trainerUsername":"Carlos.Diaz","trainerFirstName":"Carlos","trainerLastName":"Diaz","isActive":true,
             "trainingDate":"2026-10-16","trainingDuration":45,"actionType":"ADD"}""";

    private final WorkloadMessageConverter converter = new WorkloadMessagingConfig().workloadMessageConverter(
            Jackson2ObjectMapperBuilder.json().build(), Validation.buildDefaultValidatorFactory().getValidator());

    private static ActiveMQTextMessage message(String body, String type) throws Exception {
        ActiveMQTextMessage message = new ActiveMQTextMessage();
        message.setText(body);
        if (type != null) {
            message.setStringProperty("_type", type);
        }
        return message;
    }

    private InboundWorkloadMessage.Invalid invalid(String body) throws Exception {
        Object result = converter.fromMessage(message(body, "workloadUpdate"));
        assertThat(result).as("el mensaje no debia ser valido").isInstanceOf(InboundWorkloadMessage.Invalid.class);
        return (InboundWorkloadMessage.Invalid) result;
    }

    // ---- lo valido ------------------------------------------------------------------------------------------

    @Test
    @DisplayName("un aviso completo se convierte en un Valid con todos sus campos")
    void avisoCompleto_esValido() throws Exception {
        Object result = converter.fromMessage(message(VALID_BODY, "workloadUpdate"));

        assertThat(result).isEqualTo(new InboundWorkloadMessage.Valid(new WorkloadUpdateRequest("Carlos.Diaz", "Carlos",
                "Diaz", true, LocalDate.of(2026, 10, 16), 45, ActionType.ADD)));
    }

    @Test
    @DisplayName("un DELETE tambien es valido")
    void delete_esValido() throws Exception {
        Object result = converter.fromMessage(message(VALID_BODY.replace("ADD", "DELETE"), "workloadUpdate"));

        assertThat(result).isInstanceOfSatisfying(InboundWorkloadMessage.Valid.class,
                valid -> assertThat(valid.request().actionType()).isEqualTo(ActionType.DELETE));
    }

    @Test
    @DisplayName("un campo de mas no invalida el mensaje: gym-crm puede sumar datos sin romper al consumidor")
    void campoDeMas_seIgnora() throws Exception {
        Object result = converter.fromMessage(
                message(VALID_BODY.replace("{", "{\"campoNuevo\":\"x\","), "workloadUpdate"));

        assertThat(result).isInstanceOf(InboundWorkloadMessage.Valid.class);
    }

    // ---- lo que no se puede leer ----------------------------------------------------------------------------

    @Test
    @DisplayName("un JSON roto es Invalid y conserva el cuerpo original")
    void jsonRoto_esInvalidoYConservaElCuerpo() throws Exception {
        InboundWorkloadMessage.Invalid result = invalid("{\"trainerUsername\":\"Carlos.Diaz\", esto no es json");

        assertThat(result.rawBody()).isEqualTo("{\"trainerUsername\":\"Carlos.Diaz\", esto no es json");
        assertThat(result.reason()).startsWith("No se pudo leer el mensaje como un aviso de workload");
    }

    @Test
    @DisplayName("sin la propiedad _type no se sabe que es: Invalid")
    void sinTipo_esInvalido() throws Exception {
        Object result = converter.fromMessage(message(VALID_BODY, null));

        assertThat(result).isInstanceOf(InboundWorkloadMessage.Invalid.class);
    }

    @Test
    @DisplayName("un tipo desconocido es Invalid")
    void tipoDesconocido_esInvalido() throws Exception {
        Object result = converter.fromMessage(message(VALID_BODY, "otraCosa"));

        assertThat(result).isInstanceOf(InboundWorkloadMessage.Invalid.class);
    }

    @Test
    @DisplayName("un tipo con el NOMBRE DE UNA CLASE no se acepta: el convertidor de Spring lo instanciaria, y aca solo vale workloadUpdate")
    void tipoConNombreDeClase_esInvalido() throws Exception {
        Object result = converter.fromMessage(
                message(VALID_BODY, "com.gymcrm.workload.dto.WorkloadUpdateRequest"));

        assertThat(result).isInstanceOfSatisfying(InboundWorkloadMessage.Invalid.class, invalid ->
                assertThat(invalid.reason()).startsWith("Tipo de mensaje no soportado"));
    }

    @Test
    @DisplayName("el motivo de un tipo no soportado no cita caracteres de control ni es largo")
    void tipoNoSoportado_motivoLimpio() throws Exception {
        Object result = converter.fromMessage(message(VALID_BODY, "malo\nINFO linea inventada\u0000" + "x".repeat(500)));

        assertThat(result).isInstanceOfSatisfying(InboundWorkloadMessage.Invalid.class, invalid ->
                assertThat(invalid.reason()).doesNotContain("\n").doesNotContain("\u0000").hasSizeLessThan(120));
    }

    @Test
    @DisplayName("una accion que no es ADD ni DELETE es Invalid")
    void accionDesconocida_esInvalida() throws Exception {
        assertThat(invalid(VALID_BODY.replace("\"ADD\"", "\"REMOVE\"")).reason()).contains("No se pudo leer");
    }

    @Test
    @DisplayName("una fecha con formato incorrecto es Invalid")
    void fechaConFormatoIncorrecto_esInvalida() throws Exception {
        assertThat(invalid(VALID_BODY.replace("2026-10-16", "16/10/2026")).reason()).contains("No se pudo leer");
    }

    @Test
    @DisplayName("el motivo de un valor ilegible nombra el campo y el tipo esperado, pero nunca cita el valor recibido")
    void valorIlegible_motivoNoCitaElValor() throws Exception {
        String reason = invalid(VALID_BODY.replace("45", "\"hunter2\"")).reason();

        assertThat(reason).contains("trainingDuration").contains("int").doesNotContain("hunter2");
    }

    @Test
    @DisplayName("el motivo de una fecha imposible nombra el campo, no la fecha que llego")
    void fechaImposible_motivoNoCitaLaFecha() throws Exception {
        String reason = invalid(VALID_BODY.replace("2026-10-16", "2026-02-30")).reason();

        assertThat(reason).contains("trainingDate").doesNotContain("2026-02-30").doesNotContain("FEBRUARY");
    }

    @Test
    @DisplayName("el motivo de un JSON roto dice donde se corto, no que texto llego")
    void jsonRoto_motivoNoCitaElTexto() throws Exception {
        assertThat(invalid("hunter2").reason()).contains("JSON mal formado").doesNotContain("hunter2");
        assertThat(invalid("{\"trainerUsername\":\"x\", esto no es json").reason())
                .contains("JSON mal formado").doesNotContain("esto");
    }

    @Test
    @DisplayName("un mensaje vacio o con JSON null es Invalid")
    void vacioONull_esInvalido() throws Exception {
        assertThat(invalid("")).isNotNull();
        assertThat(invalid("null")).isNotNull();
    }

    @Test
    @DisplayName("un mensaje que no es de texto es Invalid y no tiene cuerpo que conservar")
    void mensajeQueNoEsTexto_esInvalido() throws Exception {
        ActiveMQObjectMessage message = new ActiveMQObjectMessage();
        message.setStringProperty("_type", "workloadUpdate");

        Object result = converter.fromMessage(message);

        assertThat(result).isInstanceOfSatisfying(InboundWorkloadMessage.Invalid.class,
                invalid -> assertThat(invalid.rawBody()).isNull());
    }

    // ---- informacion requerida ausente ----------------------------------------------------------------------

    @Test
    @DisplayName("sin la duracion (informacion requerida) es Invalid y el motivo nombra el campo")
    void sinDuracion_esInvalido() throws Exception {
        InboundWorkloadMessage.Invalid result = invalid(VALID_BODY.replace("\"trainingDuration\":45,", ""));

        assertThat(result.reason()).contains("trainingDuration");
    }

    @Test
    @DisplayName("sin el username del trainer, o con uno en blanco, es Invalid")
    void sinUsername_esInvalido() throws Exception {
        assertThat(invalid(VALID_BODY.replace("\"trainerUsername\":\"Carlos.Diaz\",", "")).reason())
                .contains("trainerUsername");
        assertThat(invalid(VALID_BODY.replace("Carlos.Diaz", "  ")).reason()).contains("trainerUsername");
    }

    @Test
    @DisplayName("sin isActive, sin fecha o sin accion es Invalid")
    void sinCamposObligatorios_esInvalido() throws Exception {
        assertThat(invalid(VALID_BODY.replace("\"isActive\":true,", "")).reason()).contains("isActive");
        assertThat(invalid(VALID_BODY.replace("\"trainingDate\":\"2026-10-16\",", "")).reason())
                .contains("trainingDate");
        assertThat(invalid(VALID_BODY.replace(",\"actionType\":\"ADD\"", "")).reason()).contains("actionType");
    }

    @Test
    @DisplayName("una duracion negativa, cero o de mas de un dia es Invalid")
    void duracionFueraDeRango_esInvalida() throws Exception {
        assertThat(invalid(VALID_BODY.replace("45", "-5")).reason()).contains("trainingDuration");
        assertThat(invalid(VALID_BODY.replace("45", "0")).reason()).contains("trainingDuration");
        assertThat(invalid(VALID_BODY.replace("45", "1441")).reason()).contains("trainingDuration");
    }

    @Test
    @DisplayName("si faltan varios campos, el motivo los nombra a todos, ordenados")
    void variosFaltantes_seNombranTodos() throws Exception {
        InboundWorkloadMessage.Invalid result = invalid("{\"trainerFirstName\":\"Carlos\"}");

        assertThat(result.reason()).contains("actionType", "isActive", "trainerLastName", "trainerUsername",
                "trainingDate", "trainingDuration");
        assertThat(result.reason().indexOf("actionType")).isLessThan(result.reason().indexOf("trainingDuration"));
    }

    // ---- que se conserva y que no ---------------------------------------------------------------------------

    @Test
    @DisplayName("conserva las propiedades utiles del mensaje original para la DLQ")
    void conservaLasPropiedadesOriginales() throws Exception {
        ActiveMQTextMessage message = message("no es json", "workloadUpdate");
        message.setStringProperty("JMSXGroupID", "Carlos.Diaz");
        message.setStringProperty("transactionId", "tx-12345678");
        message.setStringProperty("otraPropiedad", "no se copia");

        InboundWorkloadMessage.Invalid result = (InboundWorkloadMessage.Invalid) converter.fromMessage(message);

        assertThat(result.properties()).containsOnly(Map.entry("_type", "workloadUpdate"),
                Map.entry("JMSXGroupID", "Carlos.Diaz"), Map.entry("transactionId", "tx-12345678"));
    }

    @Test
    @DisplayName("el motivo no cita el contenido recibido ni tiene saltos de linea, y es corto")
    void elMotivoNoCitaElContenido() throws Exception {
        String secretName = "NombreMuyPersonalQueNoDebeLoguearse";
        InboundWorkloadMessage.Invalid result = invalid("{\n\"trainerFirstName\":\"" + secretName + "\",\n esto no es json");

        assertThat(result.reason()).doesNotContain(secretName).doesNotContain("\n").doesNotContain("[Source");
        assertThat(result.reason().length()).isLessThanOrEqualTo(400);
    }

    @Test
    @DisplayName("toMessage delega en el convertidor JSON de Spring (completa el contrato de MessageConverter)")
    void toMessage_delega() throws Exception {
        Session session = mock(Session.class);
        when(session.createTextMessage(anyString())).thenAnswer(invocation -> {
            ActiveMQTextMessage created = new ActiveMQTextMessage();
            created.setText(invocation.getArgument(0));
            return created;
        });
        MappingJackson2MessageConverter json = new MappingJackson2MessageConverter();
        json.setTargetType(MessageType.TEXT);
        json.setTypeIdPropertyName("_type");
        WorkloadMessageConverter delegating = new WorkloadMessageConverter(json,
                Validation.buildDefaultValidatorFactory().getValidator());

        jakarta.jms.Message message = delegating.toMessage(Map.of("a", 1), session);

        assertThat(((jakarta.jms.TextMessage) message).getText()).isEqualTo("{\"a\":1}");
    }
}
