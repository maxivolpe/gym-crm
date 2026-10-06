package com.gymcrm.controller;

import com.gymcrm.domain.TrainingType;
import com.gymcrm.service.TrainingTypeService;
import com.gymcrm.support.WebMvcSliceSecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static com.gymcrm.support.TestAuth.asUser;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TrainingTypeController.class)
@Import(WebMvcSliceSecurityConfig.class)
class TrainingTypeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private TrainingTypeService trainingTypeService;

    @Test
    void getTrainingTypes_autenticado_devuelveElCatalogo() throws Exception {
        when(trainingTypeService.getAllTrainingTypes())
                .thenReturn(List.of(new TrainingType("YOGA"), new TrainingType("FITNESS")));

        mockMvc.perform(get("/api/training-types").with(asUser("Ana.Lopez")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].trainingType").value("YOGA"));
    }
}
