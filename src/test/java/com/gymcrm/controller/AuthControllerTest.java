package com.gymcrm.controller;

import com.gymcrm.exception.AuthenticationException;
import com.gymcrm.service.AuthenticationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AuthenticationService authenticationService;

    private String basic(String username, String password) {
        String raw = username + ":" + password;
        return "Basic " + Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void login_credencialesValidas_devuelve200() throws Exception {
        mockMvc.perform(get("/api/auth/login").header("Authorization", basic("Ana.Lopez", "pw")))
                .andExpect(status().isOk());

        verify(authenticationService).authenticate("Ana.Lopez", "pw");
    }

    @Test
    void login_credencialesInvalidas_devuelve401() throws Exception {
        doThrow(new AuthenticationException("Credenciales invalidas"))
                .when(authenticationService).authenticate("Ana.Lopez", "mala");

        mockMvc.perform(get("/api/auth/login").header("Authorization", basic("Ana.Lopez", "mala")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void login_sinCabeceraAuthorization_devuelve401YNoLlamaAlService() throws Exception {
        mockMvc.perform(get("/api/auth/login"))
                .andExpect(status().isUnauthorized());

        verify(authenticationService, never()).authenticate(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void changePassword_credencialesValidas_devuelve200() throws Exception {
        mockMvc.perform(put("/api/auth/password")
                        .header("Authorization", basic("Ana.Lopez", "old"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"nueva123\"}"))
                .andExpect(status().isOk());

        verify(authenticationService).changePassword("Ana.Lopez", "old", "nueva123");
    }

    @Test
    void changePassword_newPasswordEnBlanco_devuelve400() throws Exception {
        mockMvc.perform(put("/api/auth/password")
                        .header("Authorization", basic("Ana.Lopez", "old"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"\"}"))
                .andExpect(status().isBadRequest());
    }
}
