-- Usuários da plataforma. A senha é guardada apenas como hash BCrypt.
CREATE TABLE users (
    id            UUID         PRIMARY KEY,
    name          VARCHAR(120) NOT NULL,
    email         VARCHAR(180) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL
);

-- O e-mail é o login: único, sempre gravado em minúsculas pela aplicação.
CREATE UNIQUE INDEX ux_users_email ON users (email);
