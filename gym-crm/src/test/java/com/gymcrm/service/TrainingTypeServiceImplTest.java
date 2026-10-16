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
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TrainingTypeServiceImplTest {

    @Mock
    private TrainingTypeDao trainingTypeDao;

    private TrainingTypeServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new TrainingTypeServiceImpl(trainingTypeDao);
    }

    @Test
    void getAllTrainingTypes_delegaEnElDao() {
        List<TrainingType> catalog = List.of(new TrainingType("YOGA"), new TrainingType("FITNESS"));
        when(trainingTypeDao.findAll()).thenReturn(catalog);

        assertEquals(catalog, service.getAllTrainingTypes());
    }
}
