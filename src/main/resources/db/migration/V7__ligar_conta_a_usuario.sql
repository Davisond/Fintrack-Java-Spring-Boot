-- Usuário "legado": dono das contas criadas antes da autenticação existir.
-- id fixo para o código poder se referir a ele; a senha não é um hash BCrypt,
-- então nenhuma senha digitada confere e ninguém consegue fazer login com ele.
INSERT INTO usuario (id, email, senha)
VALUES ('00000000-0000-0000-0000-000000000000', 'legado@fintrack.local', 'sem-login');

ALTER TABLE conta ADD COLUMN usuario_id UUID;

UPDATE conta SET usuario_id = '00000000-0000-0000-0000-000000000000';

ALTER TABLE conta ALTER COLUMN usuario_id SET NOT NULL;

ALTER TABLE conta
    ADD CONSTRAINT fk_conta_usuario
    FOREIGN KEY (usuario_id) REFERENCES usuario (id);

-- toda consulta de conta passa a filtrar por dono (passo 8)
CREATE INDEX idx_conta_usuario ON conta (usuario_id);
