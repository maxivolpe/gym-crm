package com.gymcrm.component.support;

/** Los dos tipos de perfil de gym-crm y donde vive el de cada uno en la API. */
public enum Role {

    TRAINEE("/api/trainees"),
    TRAINER("/api/trainers");

    private final String basePath;

    Role(String basePath) {
        this.basePath = basePath;
    }

    /** {@code /api/trainees/Ana.Lopez}: el perfil de ese usuario (y la base de sus sub-recursos). */
    public String profilePath(String username) {
        return basePath + "/" + username;
    }
}
