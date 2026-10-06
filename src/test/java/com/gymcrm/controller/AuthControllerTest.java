package com.gymcrm.controller;

import com.gymcrm.exception.AccountLockedException;
import com.gymcrm.exception.AuthenticationException;
import com.gymcrm.security.jwt.IssuedToken;
import com.gymcrm.service.AuthenticationService;
import com.gymcrm.support.WebMvcSliceSecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.time.Instant;

import static com.gymcrm.support.TestAuth.asUser;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@Import(WebMvcSliceSecurityConfig.class)
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AuthenticationService authenticationService;

    // --- login ---------------------------------------------------------------------------------

    @Test
    void login_credencialesValidas_devuelve200ConElTokenBearer() throws Exception {
        when(authenticationService.login("Ana.Lopez", "pw")).thenReturn(new IssuedToken("jwt-firmado",
                Instant.parse("2026-01-15T10:00:00Z"), Instant.parse("2026-01-15T10:30:00Z")));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Ana.Lopez\",\"password\":\"pw\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("jwt-firmado"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(1800));
    }

    @Test
    void login_credencialesInvalidas_devuelve401() throws Exception {
        doThrow(new AuthenticationException("Credenciales invalidas"))
                .when(authenticationService).login("Ana.Lopez", "mala");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Ana.Lopez\",\"password\":\"mala\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void login_usuarioBloqueado_devuelve429ConRetryAfter() throws Exception {
        doThrow(new AccountLockedException("bloqueado", Duration.ofMinutes(4).plusSeconds(30)))
                .when(authenticationService).login("Ana.Lopez", "pw");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Ana.Lopez\",\"password\":\"pw\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "270"));
    }

    @Test
    void login_sinBody_devuelve400YNoLlamaAlService() throws Exception {
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());

        verify(authenticationService, never()).login(anyString(), anyString());
    }

    @Test
    void login_sinPassword_devuelve400() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Ana.Lopez\"}"))
                .andExpect(status().isBadRequest());
    }

    // --- change password -----------------------------------------------------------------------

    @Test
    void changePassword_propioUsuario_devuelve200() throws Exception {
        mockMvc.perform(put("/api/auth/password")
                        .with(asUser("Ana.Lopez"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Ana.Lopez\",\"oldPassword\":\"old\",\"newPassword\":\"nueva123\"}"))
                .andExpect(status().isOk());

        verify(authenticationService).changePassword("Ana.Lopez", "old", "nueva123");
    }

    @Test
    void changePassword_deOtroUsuario_devuelve403YNuncaLlamaAlService() throws Exception {
        mockMvc.perform(put("/api/auth/password")
                        .with(asUser("Ana.Lopez"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Carlos.Diaz\",\"oldPassword\":\"old\",\"newPassword\":\"nueva123\"}"))
                .andExpect(status().isForbidden());

        verify(authenticationService, never()).changePassword(anyString(), anyString(), anyString());
    }

    @Test
    void changePassword_passwordActualIncorrecta_devuelve401() throws Exception {
        doThrow(new AuthenticationException("Credenciales invalidas"))
                .when(authenticationService).changePassword("Ana.Lopez", "mala", "nueva123");

        mockMvc.perform(put("/api/auth/password")
                        .with(asUser("Ana.Lopez"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Ana.Lopez\",\"oldPassword\":\"mala\",\"newPassword\":\"nueva123\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void changePassword_usuarioBloqueado_devuelve429() throws Exception {
        doThrow(new AccountLockedException("bloqueado", Duration.ofSeconds(30)))
                .when(authenticationService).changePassword("Ana.Lopez", "old", "nueva123");

        mockMvc.perform(put("/api/auth/password")
                        .with(asUser("Ana.Lopez"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Ana.Lopez\",\"oldPassword\":\"old\",\"newPassword\":\"nueva123\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "30"));
    }

    @Test
    void changePassword_faltaOldPassword_devuelve400() throws Exception {
        mockMvc.perform(put("/api/auth/password")
                        .with(asUser("Ana.Lopez"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Ana.Lopez\",\"newPassword\":\"nueva123\"}"))
                .andExpect(status().isBadRequest());

        verify(authenticationService, never()).changePassword(anyString(), anyString(), anyString());
    }

    @Test
    void changePassword_faltaUsername_devuelve400() throws Exception {
        mockMvc.perform(put("/api/auth/password")
                        .with(asUser("Ana.Lopez"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"oldPassword\":\"old\",\"newPassword\":\"nueva123\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void changePassword_newPasswordEnBlanco_devuelve400() throws Exception {
        mockMvc.perform(put("/api/auth/password")
                        .with(asUser("Ana.Lopez"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Ana.Lopez\",\"oldPassword\":\"old\",\"newPassword\":\"\"}"))
                .andExpect(status().isBadRequest());
    }
}
