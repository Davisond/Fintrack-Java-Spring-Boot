ALTER TABLE lancamento ADD COLUMN conta_id UUID;
ALTER TABLE lancamento ADD COLUMN categoria_id UUID;

INSERT INTO conta (id, nome, saldo_inicial)
VALUES (gen_random_uuid(), 'Conta padrão', 0);

INSERT INTO categoria (id, nome, cor)
VALUES (gen_random_uuid(), 'Geral', '#808080');

UPDATE lancamento
   SET conta_id     = (SELECT id FROM conta WHERE nome = 'Conta padrão' LIMIT 1),
       categoria_id = (SELECT id FROM categoria WHERE nome = 'Geral' LIMIT 1);

ALTER TABLE lancamento ALTER COLUMN conta_id SET NOT NULL;
ALTER TABLE lancamento ALTER COLUMN categoria_id SET NOT NULL;

ALTER TABLE lancamento
    ADD CONSTRAINT fk_lancamento_conta
    FOREIGN KEY (conta_id) REFERENCES conta (id);

ALTER TABLE lancamento
    ADD CONSTRAINT fk_lancamento_categoria
    FOREIGN KEY (categoria_id) REFERENCES categoria (id);