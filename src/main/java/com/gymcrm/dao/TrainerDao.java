package com.gymcrm.dao;

import com.gymcrm.domain.Trainer;

import java.util.List;
import java.util.Optional;

public interface TrainerDao {

    Trainer create(Trainer trainer);

    Trainer update(Trainer trainer);

    Optional<Trainer> findById(Long id);

    Optional<Trainer> findByUsername(String username);

    List<Trainer> findAll();

    boolean usernameExists(String username);
}
