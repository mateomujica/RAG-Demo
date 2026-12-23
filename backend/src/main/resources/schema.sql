CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE IF NOT EXISTS document_chunks (
    id          BIGSERIAL PRIMARY KEY,
    doc_id      VARCHAR(100) NOT NULL,
    titulo      VARCHAR(255) NOT NULL,
    chunk_index INT          NOT NULL,
    content     TEXT         NOT NULL,
    embedding   vector(768)  NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (doc_id, chunk_index)
);

CREATE TABLE IF NOT EXISTS productos (
    id                BIGSERIAL PRIMARY KEY,
    modelo            VARCHAR(120)   NOT NULL UNIQUE,
    precio            NUMERIC(12, 2) NOT NULL,
    stock             INT            NOT NULL,
    descripcion_breve TEXT           NOT NULL
);

CREATE TABLE IF NOT EXISTS producto_embeddings (
    producto_id    BIGINT PRIMARY KEY REFERENCES productos (id) ON DELETE CASCADE,
    texto_indexado TEXT        NOT NULL,
    embedding      vector(768) NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
