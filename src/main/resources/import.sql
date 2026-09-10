-- Hibernate ejecuta este script automaticamente despues de crear el esquema
-- (spring.jpa.hibernate.ddl-auto=create-drop). Una sentencia por linea.

-- Catalogo constante de tipos de entrenamiento (Nota 12): la app lo consulta, nunca lo modifica.
insert into training_types (id, training_type_name) values (1, 'FITNESS');
insert into training_types (id, training_type_name) values (2, 'YOGA');
insert into training_types (id, training_type_name) values (3, 'ZUMBA');
insert into training_types (id, training_type_name) values (4, 'STRETCHING');
insert into training_types (id, training_type_name) values (5, 'RESISTANCE');
insert into training_types (id, training_type_name) values (6, 'CARDIO');

-- Usuarios + perfiles de trainee
insert into users (id, first_name, last_name, username, password, is_active) values (1, 'John', 'Doe', 'John.Doe', 'aB3dE9fG1h', true);
insert into users (id, first_name, last_name, username, password, is_active) values (2, 'Alice', 'Wong', 'Alice.Wong', 'xT7pQ2mN8s', true);
insert into users (id, first_name, last_name, username, password, is_active) values (3, 'Mark', 'Lopez', 'Mark.Lopez', 'qW9eR2tY6u', true);
insert into trainees (id, date_of_birth, address, user_id) values (1, '1995-05-10', '123 Main St', 1);
insert into trainees (id, date_of_birth, address, user_id) values (2, '1998-08-22', '456 Oak Ave', 2);
insert into trainees (id, date_of_birth, address, user_id) values (3, '2000-11-02', '789 Pine Rd', 3);

-- Usuarios + perfiles de trainer
insert into users (id, first_name, last_name, username, password, is_active) values (4, 'Mike', 'Smith', 'Mike.Smith', 'kL9wE2rT5y', true);
insert into users (id, first_name, last_name, username, password, is_active) values (5, 'Sara', 'Connor', 'Sara.Connor', 'pO4iU7yH2j', true);
insert into trainers (id, specialization_id, user_id) values (1, 1, 4);
insert into trainers (id, specialization_id, user_id) values (2, 2, 5);

-- Trainings de ejemplo
insert into trainings (id, trainee_id, trainer_id, training_name, training_type_id, training_date, training_duration) values (1, 1, 1, 'Morning Fitness', 1, '2026-08-10', 60);
insert into trainings (id, trainee_id, trainer_id, training_name, training_type_id, training_date, training_duration) values (2, 2, 2, 'Evening Yoga', 2, '2026-08-11', 45);
insert into trainings (id, trainee_id, trainer_id, training_name, training_type_id, training_date, training_duration) values (3, 3, 1, 'Strength Basics', 5, '2026-08-12', 50);

-- Muchos-a-muchos trainee <-> trainer (deducible de los trainings de arriba)
insert into trainees_trainers (trainee_id, trainer_id) values (1, 1);
insert into trainees_trainers (trainee_id, trainer_id) values (2, 2);
insert into trainees_trainers (trainee_id, trainer_id) values (3, 1);

-- Dejar los generadores de identidad lejos de los ids sembrados a mano.
alter table training_types alter column id restart with 100;
alter table users alter column id restart with 100;
alter table trainees alter column id restart with 100;
alter table trainers alter column id restart with 100;
alter table trainings alter column id restart with 100;
