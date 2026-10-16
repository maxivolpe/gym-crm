-- Crea en un PostgreSQL LOCAL una base y un usuario por entorno (gymcrm_dev, gymcrm_stg,
-- gymcrm_prod) para poder probar los perfiles dev, stg y prod en una sola maquina. En un despliegue
-- real cada entorno tiene su propio servidor y este script no se usa.
--
-- Uso, como superusuario. Los passwords los elegis al ejecutarlo y no quedan en el repo:
--   psql -U postgres -v dev_password=... -v stg_password=... -v prod_password=... -f scripts/postgresql/create-databases.sql
--
-- Despues, cada perfil toma su password de DB_PASSWORD (ver README, "Perfiles y entornos").
-- Se puede ejecutar mas de una vez: crea lo que falte y vuelve a fijar los passwords.
\set ON_ERROR_STOP on

select format('create role %I login', name)
from (values ('gymcrm_dev'), ('gymcrm_stg'), ('gymcrm_prod')) as roles(name)
where not exists (select 1 from pg_roles where rolname = name)
\gexec

alter role gymcrm_dev password :'dev_password';
alter role gymcrm_stg password :'stg_password';
alter role gymcrm_prod password :'prod_password';

-- Cada usuario es dueño de su base: puede crear el esquema (dev lo recrea en cada arranque, stg/prod
-- lo crean con db/postgresql/schema.sql) sin permisos sobre las bases de los otros entornos.
select format('create database %I owner %I', name, name)
from (values ('gymcrm_dev'), ('gymcrm_stg'), ('gymcrm_prod')) as dbs(name)
where not exists (select 1 from pg_database where datname = name)
\gexec
