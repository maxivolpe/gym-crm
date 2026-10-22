package com.gymcrm.broker;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BrokerPropertiesTest {

    private static BrokerProperties valid() {
        return new BrokerProperties("gym-broker", "localhost", 61616, true, "activemq-data",
                List.of("trainer-workload.updates"), "gymcrm", "s3cret-password", true);
    }

    @Test
    @DisplayName("connectorUri arma la direccion TCP con el tope de tamano de mensaje")
    void connectorUri_incluyeHostPuertoYTope() {
        assertThat(valid().connectorUri())
                .isEqualTo("tcp://localhost:61616?wireFormat.maxFrameSize=" + (1024 * 1024));
    }

    @Test
    @DisplayName("deadLetterQueue antepone DLQ. al nombre de la cola")
    void deadLetterQueue_anteponeElPrefijo() {
        assertThat(BrokerProperties.deadLetterQueue("trainer-workload.updates"))
                .isEqualTo("DLQ.trainer-workload.updates");
    }

    @Test
    @DisplayName("toString enmascara el password: un log nunca lo imprime")
    void toString_noMuestraElPassword() {
        assertThat(valid().toString()).contains("password=***").doesNotContain("s3cret-password");
    }

    @Test
    @DisplayName("la lista de colas es inmutable: no cambia si se modifica la lista original")
    void queues_esUnaCopiaInmutable() {
        List<String> original = new java.util.ArrayList<>(List.of("a"));
        BrokerProperties properties = new BrokerProperties("n", "h", 1, true, "d", original, "u", "p", true);

        original.add("b");

        assertThat(properties.queues()).containsExactly("a");
    }

    @Test
    @DisplayName("sin password el broker no arranca y el mensaje nombra la variable de entorno")
    void password_faltante_nombraLaVariable() {
        for (String missing : Arrays.asList(null, "", "   ")) {
            assertThatThrownBy(() -> new BrokerProperties("n", "h", 1, true, "d", List.of("q"), "u", missing, true))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("BROKER_PASSWORD");
        }
    }

    @Test
    @DisplayName("un placeholder sin resolver no se acepta como password (nunca se usa '${BROKER_PASSWORD}' literal)")
    void password_conPlaceholderSinResolver_seRechaza() {
        assertThatThrownBy(() -> new BrokerProperties("n", "h", 1, true, "d", List.of("q"), "u",
                "${BROKER_PASSWORD}", true))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("BROKER_PASSWORD");
    }

    @Test
    @DisplayName("puerto fuera de 0-65535 se rechaza")
    void port_fueraDeRango_seRechaza() {
        assertThatThrownBy(() -> new BrokerProperties("n", "h", -1, true, "d", List.of("q"), "u", "p", true))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("port");
        assertThatThrownBy(() -> new BrokerProperties("n", "h", 65536, true, "d", List.of("q"), "u", "p", true))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("port");
    }

    @Test
    @DisplayName("nombre, host, carpeta y usuario no pueden estar vacios")
    void camposDeTexto_vacios_seRechazan() {
        assertThatThrownBy(() -> new BrokerProperties(" ", "h", 1, true, "d", List.of("q"), "u", "p", true))
                .hasMessageContaining("name");
        assertThatThrownBy(() -> new BrokerProperties("n", "", 1, true, "d", List.of("q"), "u", "p", true))
                .hasMessageContaining("host");
        assertThatThrownBy(() -> new BrokerProperties("n", "h", 1, true, null, List.of("q"), "u", "p", true))
                .hasMessageContaining("data-directory");
        assertThatThrownBy(() -> new BrokerProperties("n", "h", 1, true, "d", List.of("q"), "", "p", true))
                .hasMessageContaining("username");
    }

    @Test
    @DisplayName("hace falta al menos una cola y ninguna puede tener nombre vacio")
    void queues_vaciasOConNombreVacio_seRechazan() {
        assertThatThrownBy(() -> new BrokerProperties("n", "h", 1, true, "d", List.of(), "u", "p", true))
                .hasMessageContaining("queues");
        assertThatThrownBy(() -> new BrokerProperties("n", "h", 1, true, "d", null, "u", "p", true))
                .hasMessageContaining("queues");
        assertThatThrownBy(() -> new BrokerProperties("n", "h", 1, true, "d", List.of("q", " "), "u", "p", true))
                .hasMessageContaining("queues");
    }
}
