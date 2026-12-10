CREATE TABLE usuario (
    id    UUID         PRIMARY KEY,
    email VARCHAR(254) NOT NULL,
    senha VARCHAR(100) NOT NULL,
    CONSTRAINT uk_usuario_email UNIQUE (email)
);
