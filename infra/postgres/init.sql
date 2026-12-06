-- Executado pelo container do PostgreSQL na primeira inicialização (docker-entrypoint-initdb.d).
-- Cada serviço tem o próprio banco (database-per-service); as tabelas são criadas pelas
-- migrations Flyway de cada serviço:
--   auth-service/src/main/resources/db/migration
--   video-service/src/main/resources/db/migration
-- O script consolidado com todas as tabelas está em infra/postgres/schema.sql (referência).

CREATE DATABASE auth_db;
CREATE DATABASE video_db;
