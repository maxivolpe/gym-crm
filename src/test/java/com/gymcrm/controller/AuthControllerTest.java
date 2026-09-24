package com.gymcrm.controller;

import com.gymcrm.exception.AuthenticationException;
import com.gymcrm.service.AuthenticationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AuthenticationService authenticationService;

    @Test
    void login_credencialesValidas_devuelve200() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Ana.Lopez\",\"password\":\"pw\"}"))
                .andExpect(status().isOk());

        verify(authenticationService).authenticate("Ana.Lopez", "pw");
    }

    @Test
    void login_credencialesInvalidas_devuelve401() throws Exception {
        doThrow(new AuthenticationException("Credenciales invalidas"))
                .when(authenticationService).authenticate("Ana.Lopez", "mala");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Ana.Lopez\",\"password\":\"mala\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void login_sinBody_devuelve400YNoLlamaAlService() throws Exception {
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());

        verify(authenticationService, never()).authenticate(anyString(), anyString());
    }

    @Test
    void login_sinPassword_devuelve400() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Ana.Lopez\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void changePassword_datosValidos_devuelve200_sinNecesitarCabeceraAuthorization() throws Exception {
        mockMvc.perform(put("/api/auth/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Ana.Lopez\",\"oldPassword\":\"old\",\"newPassword\":\"nueva123\"}"))
                .andExpect(status().isOk());

        verify(authenticationService).changePassword("Ana.Lopez", "old", "nueva123");
    }

    @Test
    void changePassword_passwordActualIncorrecta_devuelve401() throws Exception {
        doThrow(new AuthenticationException("Credenciales invalidas"))
                .when(authenticationService).changePassword("Ana.Lopez", "mala", "nueva123");

        mockMvc.perform(put("/api/auth/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Ana.Lopez\",\"oldPassword\":\"mala\",\"newPassword\":\"nueva123\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void changePassword_faltaOldPassword_devuelve400() throws Exception {
        mockMvc.perform(put("/api/auth/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Ana.Lopez\",\"newPassword\":\"nueva123\"}"))
                .andExpect(status().isBadRequest());

        verify(authenticationService, never()).changePassword(anyString(), anyString(), anyString());
    }

    @Test
    void changePassword_faltaUsername_devuelve400() throws Exception {
        mockMvc.perform(put("/api/auth/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"oldPassword\":\"old\",\"newPassword\":\"nueva123\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void changePassword_newPasswordEnBlanco_devuelve400() throws Exception {
        mockMvc.perform(put("/api/auth/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Ana.Lopez\",\"oldPassword\":\"old\",\"newPassword\":\"\"}"))
                .andExpect(status().isBadRequest());
    }
}
