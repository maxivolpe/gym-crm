package com.gymcrm.service;

import com.gymcrm.dao.TrainingTypeDao;
import com.gymcrm.domain.TrainingType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TrainingTypeServiceImplTest {

    @Mock
    private TrainingTypeDao trainingTypeDao;
    @Mock
    private AuthenticationService authenticationService;

    private TrainingTypeServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new TrainingTypeServiceImpl(trainingTypeDao, authenticationService);
    }

    @Test
    void getAllTrainingTypes_autenticaYDelegaEnElDao() {
        List<TrainingType> catalog = List.of(new TrainingType("YOGA"), new TrainingType("FITNESS"));
        when(trainingTypeDao.findAll()).thenReturn(catalog);

        assertEquals(catalog, service.getAllTrainingTypes("u", "p"));
        verify(authenticationService).authenticate("u", "p");
    }

    @Test
    void getAllTrainingTypes_sinAutenticacion_propagaLaExcepcionYNoLlegaAlDao() {
        when(authenticationService.authenticate("u", "bad"))
                .thenThrow(new com.gymcrm.exception.AuthenticationException("Credenciales invalidas"));

        assertThrows(com.gymcrm.exception.AuthenticationException.class, () ->
                service.getAllTrainingTypes("u", "bad"));
    }
}
