-- Datos iniciales de PostgreSQL para los perfiles stg y prod (spring.sql.init.data-locations).
--
-- Solo el catalogo constante training_types (Nota 12): en stg/prod no hay usuarios de demo, los
-- perfiles se crean por la API (POST /api/trainees, POST /api/trainers). Sin este catalogo el
-- health indicator trainingTypeCatalog reporta DOWN.
--
-- Idempotente, porque Spring lo ejecuta en cada arranque: solo inserta los tipos que falten. Se usa
-- INSERT ... SELECT ... WHERE NOT EXISTS (SQL estandar) y no ON CONFLICT (propio de PostgreSQL) para
-- que PostgresSchemaScriptsIntegrationTest pueda ejecutar este mismo archivo sobre H2.
insert into training_types (id, training_type_name)
select catalog.id, catalog.name
from (values (1, 'FITNESS'),
             (2, 'YOGA'),
             (3, 'ZUMBA'),
             (4, 'STRETCHING'),
             (5, 'RESISTANCE'),
             (6, 'CARDIO')) as catalog (id, name)
where not exists (select 1 from training_types existing where existing.id = catalog.id);
