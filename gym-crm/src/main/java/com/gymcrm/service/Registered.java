package com.gymcrm.service;

/**
 * Resultado de crear un perfil: la entidad persistida MAS el password en texto plano que se acaba
 * de generar. La entidad ya solo guarda el hash BCrypt (no hay forma de recuperar el original), asi
 * que esta es la UNICA oportunidad de entregarle su password al usuario: el controller lo devuelve
 * en la respuesta del alta, una vez, y nunca mas se puede leer.
 *
 * @param profile     el Trainee/Trainer/User creado
 * @param rawPassword el password generado, sin hashear
 */
public record Registered<T>(T profile, String rawPassword) {

    /**
     * El toString() de un record imprimiria el password: {@code createTraineeProfile} lleva
     * {@code @EnableReturnValueLogging}, o sea que {@code LoggingAspect} loguea este objeto tal cual.
     */
    @Override
    public String toString() {
        return "Registered[profile=" + profile + ", rawPassword=****]";
    }
}
