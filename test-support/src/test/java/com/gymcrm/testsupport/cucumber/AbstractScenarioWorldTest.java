package com.gymcrm.testsupport.cucumber;

import com.gymcrm.testsupport.http.ApiClient;
import com.gymcrm.testsupport.http.ApiResponse;
import org.junit.jupiter.api.Test;

import java.net.http.HttpHeaders;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** La base que comparten los tres "mundos de escenario": si ella falla, fallan los tres juegos de escenarios. */
class AbstractScenarioWorldTest {

    /** Un mundo minimo: cada nombre del feature es su username con el sufijo del escenario. */
    private static class World extends AbstractScenarioWorld {

        @Override
        public ApiClient http() {
            throw new UnsupportedOperationException("no se usa en este test");
        }

        @Override
        protected String resolvePlaceholder(String name) {
            return name.replace(' ', '.') + suffix();
        }

        String suffixOfThisScenario() {
            return suffix();
        }
    }

    @Test
    void cada_marcador_del_texto_se_reemplaza_por_el_dato_real_de_esa_persona() {
        World world = new World();

        String expanded = world.expand("/api/trainees/{Ana Lopez}/trainers/{Luis Gomez}");

        assertThat(expanded).isEqualTo("/api/trainees/Ana.Lopez" + world.suffixOfThisScenario()
                + "/trainers/Luis.Gomez" + world.suffixOfThisScenario());
    }

    @Test
    void un_texto_sin_marcadores_queda_igual() {
        assertThat(new World().expand("/api/training-types")).isEqualTo("/api/training-types");
    }

    @Test
    void las_llaves_de_un_cuerpo_json_no_se_toman_por_marcadores() {
        String body = "{\"isActive\":true,\"list\":{}}";

        assertThat(new World().expand(body)).isEqualTo(body);
    }

    @Test
    void los_caracteres_especiales_del_reemplazo_se_conservan_tal_cual() {
        World world = new World() {
            @Override
            protected String resolvePlaceholder(String name) {
                return "a$1\\b";
            }
        };

        assertThat(world.expand("x={Alguien}")).isEqualTo("x=a$1\\b");
    }

    @Test
    void el_sufijo_son_seis_letras_minusculas() {
        assertThat(new World().suffixOfThisScenario()).matches("[a-z]{6}");
    }

    @Test
    void la_respuesta_y_el_dato_anotado_se_recuerdan() {
        World world = new World();
        ApiResponse response = new ApiResponse(200, HttpHeaders.of(Map.of(), (name, value) -> true), "{}");

        world.respondedWith(response);
        world.note("abc");

        assertThat(world.response()).isSameAs(response);
        assertThat(world.note()).isEqualTo("abc");
    }

    @Test
    void pedir_la_respuesta_o_el_dato_antes_de_que_existan_falla_con_un_mensaje_claro() {
        World world = new World();

        assertThatThrownBy(world::response).isInstanceOf(IllegalStateException.class).hasMessageContaining("ningun pedido");
        assertThatThrownBy(world::note).isInstanceOf(IllegalStateException.class).hasMessageContaining("ningun dato");
    }
}
