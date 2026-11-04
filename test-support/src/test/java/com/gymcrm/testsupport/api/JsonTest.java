package com.gymcrm.testsupport.api;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** El armado de cuerpos JSON de los escenarios: con Jackson, en el orden dado y sin los valores nulos. */
class JsonTest {

    @Test
    void arma_un_objeto_con_los_campos_en_el_orden_dado() {
        assertThat(Json.object("firstName", "Ana", "trainingDuration", 60)).isEqualTo("{\"firstName\":\"Ana\",\"trainingDuration\":60}");
    }

    @Test
    void omite_los_campos_nulos() {
        assertThat(Json.object("firstName", "Ana", "address", null)).isEqualTo("{\"firstName\":\"Ana\"}");
    }

    @Test
    void escapa_las_comillas_en_vez_de_romper_el_json() {
        assertThat(Json.object("name", "di \"hola\"")).isEqualTo("{\"name\":\"di \\\"hola\\\"\"}");
    }

    @Test
    void acepta_listas_y_objetos_anidados() {
        String json = Json.object("trainersList", List.of(Map.of("trainerUsername", "Luis.Gomez")));

        assertThat(json).isEqualTo("{\"trainersList\":[{\"trainerUsername\":\"Luis.Gomez\"}]}");
    }

    @Test
    void sin_campos_es_un_objeto_vacio() {
        assertThat(Json.object()).isEqualTo("{}");
    }
}
