package com.gymcrm.support;

import com.jayway.jsonpath.JsonPath;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Altas por la API real para los tests de integracion: devuelve las credenciales y el token de la cuenta. */
public final class ApiFixtures {

    private static final MediaType JSON = MediaType.APPLICATION_JSON;

    private ApiFixtures() {
    }

    public record Account(String username, String password, String token) {
        public String bearer() {
            return "Bearer " + token;
        }
    }

    public static Account registerTrainee(MockMvc mockMvc, String firstName, String lastName) throws Exception {
        return register(mockMvc, "/api/trainees",
                "{\"firstName\":\"" + firstName + "\",\"lastName\":\"" + lastName + "\"}");
    }

    public static Account registerTrainer(MockMvc mockMvc, String firstName, String lastName, String specialization)
            throws Exception {
        return register(mockMvc, "/api/trainers", "{\"firstName\":\"" + firstName + "\",\"lastName\":\"" + lastName
                + "\",\"specialization\":\"" + specialization + "\"}");
    }

    private static Account register(MockMvc mockMvc, String path, String body) throws Exception {
        String response = mockMvc.perform(post(path).contentType(JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return new Account(JsonPath.read(response, "$.username"), JsonPath.read(response, "$.password"),
                JsonPath.read(response, "$.token"));
    }
}
