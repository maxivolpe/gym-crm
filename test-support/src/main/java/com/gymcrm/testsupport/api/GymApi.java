package com.gymcrm.testsupport.api;

import com.gymcrm.testsupport.http.ApiClient;
import com.gymcrm.testsupport.http.ApiResponse;

/**
 * La API de gym-crm vista por los escenarios, de componente y de integracion: un metodo por operacion del negocio, para que
 * los pasos hablen de "registrar un trainee" y no de como se arma un POST. No decide nada ni verifica nada: solo manda y
 * devuelve. Vive aca para que los dos juegos de tests le hablen a gym-crm con el mismo cliente.
 */
public final class GymApi {

    private final ApiClient http;

    public GymApi(ApiClient http) {
        this.http = http;
    }

    /** Para los escenarios que mandan un pedido "a mano" (cuerpo roto, metodo o tipo de contenido raros). */
    public ApiClient http() {
        return http;
    }

    public ApiResponse registerTrainee(String firstName, String lastName, String dateOfBirth, String address) {
        return http.post("/api/trainees")
                .json(Json.object("firstName", firstName, "lastName", lastName, "dateOfBirth", dateOfBirth,
                        "address", address))
                .send();
    }

    public ApiResponse registerTrainer(String firstName, String lastName, String specialization) {
        return http.post("/api/trainers")
                .json(Json.object("firstName", firstName, "lastName", lastName, "specialization", specialization))
                .send();
    }

    public ApiResponse login(String username, String password) {
        return http.post("/api/auth/login").json(Json.object("username", username, "password", password)).send();
    }

    public ApiResponse changePassword(String token, String username, String oldPassword, String newPassword) {
        return send("PUT", "/api/auth/password", token,
                Json.object("username", username, "oldPassword", oldPassword, "newPassword", newPassword));
    }

    public ApiResponse addTraining(String token, String traineeUsername, String trainerUsername, String name,
                                   String date, int minutes) {
        return send("POST", "/api/trainings", token, Json.object("traineeUsername", traineeUsername,
                "trainerUsername", trainerUsername, "trainingName", name, "trainingDate", date,
                "trainingDuration", minutes));
    }

    /** Cualquier pedido con un token (o sin el, si es {@code null}) y un cuerpo JSON opcional. */
    public ApiResponse send(String method, String path, String token, String jsonBody) {
        ApiClient.Request request = http.request(method, path);
        if (token != null) {
            request.bearer(token);
        }
        if (jsonBody != null) {
            request.json(jsonBody);
        }
        return request.send();
    }
}
