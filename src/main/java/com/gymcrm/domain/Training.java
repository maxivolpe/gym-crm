package com.gymcrm.domain;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Une a un Trainee con un Trainer en una fecha concreta. Guarda solo los IDs (no los objetos
 * Trainee/Trainer completos, tal cual pide el diagrama con "Trainee Id" / "Trainer Id") para
 * que el Map de trainings no quede acoplado a los otros dos Maps ni corra riesgo de guardar
 * una copia desactualizada del perfil.
 */
public class Training {

    private Long trainingId;
    private Long traineeId;
    private Long trainerId;
    private String trainingName;
    private TrainingType trainingType;
    private LocalDate trainingDate;
    private int trainingDuration; // duracion en minutos

    public Training() {
    }

    public Training(Long traineeId, Long trainerId, String trainingName, TrainingType trainingType,
                     LocalDate trainingDate, int trainingDuration) {
        this.traineeId = traineeId;
        this.trainerId = trainerId;
        this.trainingName = trainingName;
        this.trainingType = trainingType;
        this.trainingDate = trainingDate;
        this.trainingDuration = trainingDuration;
    }

    public Long getTrainingId() {
        return trainingId;
    }

    public void setTrainingId(Long trainingId) {
        this.trainingId = trainingId;
    }

    public Long getTraineeId() {
        return traineeId;
    }

    public void setTraineeId(Long traineeId) {
        this.traineeId = traineeId;
    }

    public Long getTrainerId() {
        return trainerId;
    }

    public void setTrainerId(Long trainerId) {
        this.trainerId = trainerId;
    }

    public String getTrainingName() {
        return trainingName;
    }

    public void setTrainingName(String trainingName) {
        this.trainingName = trainingName;
    }

    public TrainingType getTrainingType() {
        return trainingType;
    }

    public void setTrainingType(TrainingType trainingType) {
        this.trainingType = trainingType;
    }

    public LocalDate getTrainingDate() {
        return trainingDate;
    }

    public void setTrainingDate(LocalDate trainingDate) {
        this.trainingDate = trainingDate;
    }

    public int getTrainingDuration() {
        return trainingDuration;
    }

    public void setTrainingDuration(int trainingDuration) {
        this.trainingDuration = trainingDuration;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Training training = (Training) o;
        // Mismo criterio que en User#equals: un Training sin id todavia solo es igual a si mismo,
        // no a cualquier otro Training recien creado que tambien tenga trainingId == null.
        if (trainingId == null || training.trainingId == null) return false;
        return trainingId.equals(training.trainingId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(trainingId);
    }

    @Override
    public String toString() {
        return "Training{" +
                "trainingId=" + trainingId +
                ", traineeId=" + traineeId +
                ", trainerId=" + trainerId +
                ", trainingName='" + trainingName + '\'' +
                ", trainingType=" + trainingType +
                ", trainingDate=" + trainingDate +
                ", trainingDuration=" + trainingDuration +
                '}';
    }
}
