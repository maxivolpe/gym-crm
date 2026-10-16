package com.gymcrm.actuator.metrics;

/**
 * Catalogo de las metricas propias (punto 2.b). Micrometer usa nombres con puntos; el registro de
 * Prometheus los traduce a guiones bajos y agrega el sufijo de unidad/tipo. Todas llevan ademas las
 * etiquetas comunes {@code application} y {@code environment} (ver application.properties).
 *
 * <table>
 *     <tr><th>Micrometer</th><th>Prometheus</th><th>Que mide</th></tr>
 *     <tr><td>{@value #REGISTRATIONS}</td><td>gymcrm_registrations_total{type, result}</td>
 *         <td>Altas de trainee/trainer ({@code @Counted} en los services)</td></tr>
 *     <tr><td>{@value #LOGINS}</td><td>gymcrm_logins_total{result}</td>
 *         <td>Intentos de login, exitosos y fallidos ({@code @Counted} en AuthController)</td></tr>
 *     <tr><td>{@value #TRAINING_CREATION}</td><td>gymcrm_trainings_creation_seconds_{count,sum,max}</td>
 *         <td>Cantidad y duracion de las altas de training ({@code @Timed})</td></tr>
 *     <tr><td>{@value #ACTIVE_USERS}</td><td>gymcrm_users_active{role}</td>
 *         <td>Usuarios activos por rol, leidos de la base en cada scrape ({@link ActiveUsersMetrics})</td></tr>
 * </table>
 *
 * <p>Los contadores y el timer aparecen en /actuator/prometheus a partir del primer evento; el
 * gauge, desde el arranque.</p>
 */
public final class MetricNames {

    public static final String REGISTRATIONS = "gymcrm.registrations";
    public static final String REGISTRATIONS_DESCRIPTION = "Altas de perfiles de trainee y trainer";

    public static final String LOGINS = "gymcrm.logins";
    public static final String LOGINS_DESCRIPTION = "Intentos de login por resultado";

    public static final String TRAINING_CREATION = "gymcrm.trainings.creation";
    public static final String TRAINING_CREATION_DESCRIPTION = "Tiempo de alta de un training";

    public static final String ACTIVE_USERS = "gymcrm.users.active";
    public static final String ACTIVE_USERS_DESCRIPTION = "Usuarios activos por rol";

    public static final String TAG_TYPE = "type";
    public static final String TAG_ROLE = "role";
    public static final String TRAINEE = "trainee";
    public static final String TRAINER = "trainer";

    private MetricNames() {
    }
}
