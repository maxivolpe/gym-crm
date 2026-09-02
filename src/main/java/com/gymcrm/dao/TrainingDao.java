package com.gymcrm.dao;

import com.gymcrm.domain.Training;

import java.util.List;
import java.util.Optional;

public interface TrainingDao {

    Training create(Training training);

    Optional<Training> findById(Long id);

    List<Training> findAll();
}
