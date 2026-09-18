package com.gymcrm.service;

import com.gymcrm.dao.TrainingTypeDao;
import com.gymcrm.domain.TrainingType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class TrainingTypeServiceImpl implements TrainingTypeService {

    private final TrainingTypeDao trainingTypeDao;
    private final AuthenticationService authenticationService;

    public TrainingTypeServiceImpl(TrainingTypeDao trainingTypeDao, AuthenticationService authenticationService) {
        this.trainingTypeDao = trainingTypeDao;
        this.authenticationService = authenticationService;
    }

    @Override
    public List<TrainingType> getAllTrainingTypes(String username, String password) {
        authenticationService.authenticate(username, password);
        return trainingTypeDao.findAll();
    }
}
