-- Esquema completo da FIAP X (referência/entregável). Em execução, quem aplica é o Flyway.

-- ===================== auth_db =====================
\connect auth_db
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

-- ===================== video_db ====================
\connect video_db
-- Vídeos enviados pelos usuários e o andamento do processamento.
CREATE TABLE videos (
    id                UUID         PRIMARY KEY,
    owner_id          UUID         NOT NULL,
    owner_email       VARCHAR(180),
    original_filename VARCHAR(255) NOT NULL,
    size_bytes        BIGINT       NOT NULL,
    storage_key       VARCHAR(512) NOT NULL,
    status            VARCHAR(20)  NOT NULL,
    frame_count       INTEGER,
    frames_key        VARCHAR(512),
    frames_size_bytes BIGINT,
    failure_reason    VARCHAR(1000),
    created_at        TIMESTAMPTZ  NOT NULL,
    updated_at        TIMESTAMPTZ  NOT NULL,
    version           BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT ck_videos_status CHECK (status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED'))
);

-- Listagem de status por usuário, mais recentes primeiro.
CREATE INDEX ix_videos_owner_created ON videos (owner_id, created_at DESC);

-- Transactional outbox: eventos gravados na mesma transação do vídeo e publicados no RabbitMQ
-- por um relay. Garante que nenhum vídeo aceito fica sem ser enfileirado.
CREATE TABLE outbox_messages (
    id           UUID         PRIMARY KEY,
    exchange     VARCHAR(120) NOT NULL,
    routing_key  VARCHAR(120) NOT NULL,
    message_type VARCHAR(120) NOT NULL,
    payload      TEXT         NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL,
    published_at TIMESTAMPTZ
);

CREATE INDEX ix_outbox_pending ON outbox_messages (created_at) WHERE published_at IS NULL;
