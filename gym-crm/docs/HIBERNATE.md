# Modulo Hibernate

Continua sobre el modulo de Spring AOP (misma app Gym CRM, paquete `com.gymcrm`). Agrega la capa
de persistencia real con Hibernate/JPA sobre H2 en memoria.

## Esquema

```
users (id PK, first_name, last_name, username UNIQUE, password [hash BCrypt], is_active)
  |1                                   |1
  |1                                   |1
trainees (id PK, date_of_birth,      trainers (id PK, user_id FK->users UNIQUE,
          address, user_id FK UNIQUE)          specialization_id FK->training_types)
  |*  \                                  /  *|
  |    \  trainees_trainers (trainee_id FK, trainer_id FK)  -- N:M
  |*
trainings (id PK, trainee_id FK->trainees, trainer_id FK->trainers,
           training_name, training_type_id FK->training_types,
           training_date, training_duration)

training_types (id PK, training_type_name UNIQUE)   -- catalogo constante (Nota 12)
```

- **User 1:1 Trainee / Trainer** (Nota 4): composicion con `@OneToOne` (`cascade = ALL`,
  `orphanRemoval`), no herencia. Se accede como `trainee.getUser().getUsername()`.
- **Trainee N:M Trainer** (Nota 5): `@ManyToMany` + `@JoinTable(trainees_trainers)`, lado dueño
  `Trainee.trainers`.
- **Training** referencia trainee / trainer / training_type por FK con `@ManyToOne` (Nota 10).
- **TrainingType**: entidad de solo lectura; nunca se crea/actualiza desde la app (Notas 12, 14).
  Se siembra en `src/main/resources/import.sql`.
- Borrar un Trainee es hard delete y arrastra en cascada sus trainings y su fila de `users`
  (Nota 7): `Trainee.trainings` es `@OneToMany(cascade = REMOVE)`.

## Capas

`domain` (`@Entity`) -> `dao` (interfaz + impl con `EntityManager` / JPQL) -> `service`
(`@Transactional`, logica + validacion + gate de autenticacion) -> `facade` (`GymFacade`) ->
`console` (`ConsoleRunner`, demo).

- **Transacciones** (Nota 15): `@Transactional` a nivel de servicio; lecturas `readOnly = true`.
  El DAO no maneja transacciones.
- **Validacion** (Nota 3): `com.gymcrm.util.Validations` (guardas de campos obligatorios) al inicio
  de cada create/update, mas `nullable = false` en las columnas como respaldo.
- **Autenticacion** (Nota 2): en este modulo `AuthenticationService.authenticate(username, password)` era la
  primera linea de todo metodo que no fuera alta de perfil. **Desde Task_Spring_Security eso ya no es asi**:
  la autenticacion la resuelve la cadena de filtros de Spring Security (JWT) antes de llegar a los services,
  que no reciben credenciales; el password se guarda hasheado (BCrypt). Ver el README, seccion Seguridad.

## Requerimientos -> metodos

| # | Requerimiento | Metodo |
|---|---|---|
| 1 / 2 | Crear perfil Trainer / Trainee | `Trainer/TraineeService.create*Profile` |
| 3 / 4 | Match usuario/contraseña | `AuthenticationService.login` (emite el JWT) |
| 5 / 6 | Seleccionar perfil por username | `get*ByUsername(username)` |
| 7 / 8 | Cambio de password | `AuthenticationService.changePassword` |
| 9 / 10 | Actualizar perfil | `update*Profile` |
| 11 / 12 | Activar/desactivar (no idempotente) | `set*Active(username, boolean)` |
| 13 | Borrar Trainee por username | `TraineeService.deleteTraineeProfile(username)` |
| 14 / 15 | Trainings por criterios | `TrainingService.get*Trainings(...)` -> `TrainingDao.findBy*Criteria` |
| 16 | Agregar training (y asociar el trainer) | `TrainingService.createTraining` |
| 17 | Trainers no asignados a un trainee | `TrainerService.getUnassignedTrainers` |
| 18 | Actualizar lista de trainers del trainee | `TraineeService.updateTraineeTrainers` |

## Configuracion

`application.properties`: H2 en memoria, `ddl-auto=create-drop`. El esquema lo deriva Hibernate de
las `@Entity`; `import.sql` siembra el catalogo `training_types` y datos de ejemplo. El eco del SQL
(`show-sql`) estaba encendido en este modulo; desde el modulo REST esta apagado porque imprimia las
filas de `import.sql` al arrancar; para verlo:
`--logging.level.org.hibernate.SQL=DEBUG`.

## Tests

`mvn test`: unit (Mockito) para servicios/facade, slices `@DataJpaTest` para los DAO,
`@SpringBootTest` de integracion. Cobertura JaCoCo del bundle > 80% (chequeo en `verify`).
