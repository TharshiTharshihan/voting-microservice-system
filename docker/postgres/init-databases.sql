-- Runs once, the first time the database container starts with an empty volume.
-- Each service gets its own database, the same as without Docker.
CREATE DATABASE auth_db;
CREATE DATABASE voting_db;
