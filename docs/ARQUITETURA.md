# Arquitetura do FinTrack

API REST de finanças pessoais (contas, categorias, lançamentos e relatório mensal) em
Java 21 + Spring Boot 4, com PostgreSQL. Este documento mostra como o código está
organizado, as decisões mais importantes (em formato de ADR curto) e o que eu faria
diferente.

## Visão geral

```mermaid
flowchart LR
    cliente([Cliente HTTP]) -->|JSON + Bearer JWT| filtros

    subgraph api [API - Spring Boot]
        filtros[Filtros<br/>RequestIdFiltro, Spring Security,<br/>LimiteDeLoginFiltro]
        controllers[Controllers<br/>só HTTP: DTO entra, DTO sai]
        servicos[Serviços<br/>regras de negócio, @Transactional]
        repos[Repositórios<br/>Spring Data JPA]
        erros[TratadorDeErros<br/>Problem Details]
        filtros --> controllers --> servicos --> repos
        controllers -.exceções.-> erros
    end

    repos -->|SQL| banco[(PostgreSQL 16<br/>schema pelo Flyway)]
    servicos -.-> cache[(Caffeine<br/>categorias)]
    servicos -.-> metricas[Micrometer<br/>/actuator/metrics]
```

Sem Mermaid, o mesmo desenho:

```
Cliente ──HTTP──▶ Filtros ──▶ Controller ──▶ Serviço ──▶ Repositório ──▶ PostgreSQL
                  (requestId,  (DTOs,         (regras,     (Spring Data,
                   JWT, limite  @Valid)        transação,   Specification,
                   de login)       │           cache,       @Query)
                                   ▼           métrica)
                            TratadorDeErros
                            (Problem Details)
```

### Camadas e regras de dependência

| Camada | Responsabilidade | Pode usar | Nunca usa |
|---|---|---|---|
| Filtros | identificar a requisição (`requestId`), autenticar o JWT, limitar tentativas de login | configuração | serviços, repositórios |
| Controller | traduzir HTTP: ler parâmetros, validar o corpo (`@Valid`), escolher o status | serviço, DTOs | entidade, repositório |
| Serviço | regras de negócio, transação, dono dos dados (`usuarioId`) | repositórios, outros serviços | HTTP |
| Repositório | consultas (derivadas, `Specification`, `@Query` com `SUM`/`GROUP BY`) | entidades | regras |
| `TratadorDeErros` | converter exceções em `application/problem+json` | exceções | regras |

### Pacotes (por assunto)

```
com.example.fintrack
├── auth/             registro, login, token JWT, limite de tentativas de login
├── usuario/          entidade e repositório de usuário
├── conta/            contas e saldo calculado
├── categoria/        categorias (compartilhadas, com cache)
├── lancamento/       lançamentos, filtros (Specification), paginação
├── relatorio/        relatório mensal (JSON e CSV)
├── observabilidade/  requestId nos logs, health indicator do banco
├── validacao/        @ValorMonetario
├── comum/            PaginaResponse, UsuarioLogado, exceções genéricas
├── config/           segurança, configuração tipada, paginação, cache
└── controller/       TratadorDeErros (erros de todos os controllers)
```

### Uma requisição, do começo ao fim

`POST /api/v1/lancamentos` com token:

1. **`RequestIdFiltro`** gera o `requestId`, que entra no MDC e passa a aparecer em todas
   as linhas de log da requisição.
2. **Spring Security** confere a assinatura e a validade do JWT. Sem token válido: `401`.
3. **`LancamentoController`** valida o corpo (`@Valid`, `@ValorMonetario`) e lê o id do
   usuário do token (`UsuarioLogado.id`). Nunca recebe o `usuarioId` no corpo.
4. **`LancamentoServico.criar`**, dentro de uma transação, busca a conta **do usuário**
   (conta de outro usuário: `404`) e a categoria, grava o lançamento e incrementa a métrica
   `fintrack.lancamentos.criados`.
5. O serviço devolve o `LancamentoResponse` (DTO) ainda dentro da transação
   (`open-in-view: false`), e o controller responde `201` com `Location`.
6. Qualquer exceção vira Problem Details no **`TratadorDeErros`**.

### Implantação

```
docker compose up --build
┌─────────────────────────────┐      ┌──────────────────────────┐
│ api (fintrack:latest)       │      │ postgres (postgres:16)   │
│ Alpine + JRE 21 (jlink)     │─────▶│ volume fintrack-dados    │
│ usuário não-root, porta 8081│ 5432 │ healthcheck pg_isready   │
│ HEALTHCHECK /actuator/health│      └──────────────────────────┘
└─────────────────────────────┘
   depends_on: postgres (service_healthy)
```

## Decisões (ADR)

Cada decisão registra o **contexto** (o problema), a **decisão** tomada e as
**consequências** (o que se ganha e o que se paga).

### ADR-001: pacotes por assunto, não por camada
- **Contexto:** a organização clássica (`controller/`, `service/`, `repository/`) espalha
  uma funcionalidade por várias pastas e deixa tudo `public`.
- **Decisão:** um pacote por assunto (`conta/`, `lancamento/`...) com controller, serviço,
  repositório e DTOs juntos. Só o `TratadorDeErros`, que atende a todos, fica num pacote
  `controller/`.
- **Consequências:** mudar uma funcionalidade mexe em uma pasta; classes podem ser
  package-private (`RelatorioCsv`). Em compensação, as dependências entre assuntos
  (`LancamentoServico` usa `ContaServico`) não são impedidas por nenhuma ferramenta, só
  pela disciplina.

### ADR-002: a entidade JPA é o modelo (sem camada de domínio separada)
- **Contexto:** na Etapa 4 o `Lancamento` era um record de domínio mais uma entidade
  separada, com conversão nos dois sentidos. Com os relacionamentos da Etapa 5, a
  duplicação dobraria.
- **Decisão:** a entidade (`@Entity`) carrega as regras simples (construtor que valida,
  método `atualizar`), e o mundo externo só vê DTOs (records).
- **Consequências:** menos código e menos mapeamento. A entidade fica presa ao JPA
  (construtor protegido, `LAZY`), e nada fora do serviço pode recebê-la, para não esbarrar
  em `LazyInitializationException` com `open-in-view: false`.

### ADR-003: schema versionado pelo Flyway; Hibernate só valida
- **Contexto:** `ddl-auto: update` muda o banco sem histórico, sem revisão e sem volta.
- **Decisão:** toda mudança de schema é uma migration nova (`V1` a `V7`), e o Hibernate roda
  com `ddl-auto: validate`. Uma migration aplicada nunca é editada.
- **Consequências:** o banco de qualquer ambiente é reproduzível e auditável
  (`flyway_schema_history`). Mudar o schema dá mais trabalho: até renomear uma coluna exige
  uma migration.

### ADR-004: saldo calculado, não armazenado
- **Contexto:** guardar o saldo numa coluna exige atualizá-la em toda criação, alteração e
  exclusão de lançamento, e um esquecimento deixa o valor errado para sempre.
- **Decisão:** `saldoAtual = saldoInicial + receitas − despesas`, calculado no banco com
  `SUM`/`GROUP BY`, numa consulta para todas as contas do usuário.
- **Consequências:** o saldo nunca diverge dos lançamentos. Cada listagem faz a soma; com
  milhões de lançamentos por conta, seria hora de um saldo consolidado por mês.

### ADR-005: autenticação stateless com JWT (HS256); recurso de outro usuário dá 404
- **Contexto:** a API é consumida por clientes que não guardam cookie de sessão, e um
  usuário não pode nem saber que os dados de outro existem.
- **Decisão:** o login devolve um JWT assinado com HS256 (Nimbus, do Spring Security),
  válido por 1 hora, com o id do usuário no `sub`. Toda consulta filtra pelo dono, e
  recurso de outro usuário responde `404`, igual a inexistente.
- **Consequências:** nenhum estado no servidor, então escala horizontalmente. Em
  compensação, o token não pode ser revogado antes de expirar (não há logout de verdade),
  e o segredo é o mesmo para assinar e conferir (quem confere também poderia emitir).

### ADR-006: erros no formato Problem Details (RFC 9457)
- **Contexto:** cada tipo de erro saía num formato diferente, e o cliente precisava tratar
  vários.
- **Decisão:** todo erro sai como `application/problem+json` (`type`, `title`, `status`,
  `detail` e, na validação, `erros` por campo), montado no `TratadorDeErros`. O `500` nunca
  leva stack trace nem mensagem técnica (essas vão só para o log).
- **Consequências:** um único formato para o cliente tratar. Os filtros que respondem antes
  do controller (o `429` do limite de login) precisam montar o mesmo formato à mão.

### ADR-007: testes de dados com PostgreSQL real (Testcontainers), não H2
- **Contexto:** as consultas usam recursos do PostgreSQL (`NUMERIC(15,2)`, índices, a
  ordem de `GROUP BY`), e um banco em memória diferente aprovaria SQL que falha em
  produção.
- **Decisão:** `@DataJpaTest` e `@SpringBootTest` sobem um `postgres:16` em container.
- **Consequências:** os testes provam o comportamento do banco de verdade. O build precisa
  de Docker e fica mais lento (cada contexto de teste sobe um container).

### ADR-008: imagem com JRE montado por jlink sobre Alpine
- **Contexto:** a imagem com o JRE padrão ficava com cerca de 250 MB descompactada (422 MB
  no `docker images` do Docker Desktop), perto do limite de 300 MB.
- **Decisão:** build multi-stage; no estágio de build, o `jdeps` lista os módulos do Java
  que a aplicação usa e o `jlink` monta um runtime só com eles (61 MB em vez de 158 MB),
  sobre `alpine:3.22`.
- **Consequências:** imagem de 244 MB, menos pacotes com vulnerabilidades. Uma biblioteca
  nova que use um módulo carregado por reflexão (que o `jdeps` não enxerga) pode falhar só
  em tempo de execução; a lista fixa de módulos extras no `Dockerfile` precisa de atenção.

## O que eu faria diferente

- **Categorias por usuário.** Hoje são globais: qualquer usuário cria, renomeia e apaga
  uma categoria que todos veem. Num produto real, cada usuário teria as suas (com um
  conjunto inicial copiado no registro).
- **Dinheiro como tipo próprio.** Um record `Dinheiro` (valor `BigDecimal` com escala 2 e
  moeda) no lugar de `BigDecimal` solto, para a regra das 2 casas morar num lugar só, e não
  em validações espalhadas.
- **Revogação de token.** Tokens curtos (15 min) mais um *refresh token* guardado no banco,
  que pode ser revogado no logout ou numa troca de senha.
- **Limite de login compartilhado.** As contagens do `LimiteDeLoginFiltro` ficam na memória
  de cada instância; com mais de uma instância, iriam para o Redis.
- **Testes mais rápidos.** Um único container PostgreSQL reaproveitado por todas as classes
  de teste (padrão *singleton container*), em vez de um por contexto.
- **Rastreamento distribuído.** O `requestId` resolve para uma aplicação. Com mais
  serviços, o Micrometer Tracing (OpenTelemetry) propagaria o mesmo id entre eles.
- **Exclusão lógica de contas.** Hoje excluir uma conta com lançamentos é proibido
  (`409`). O comum é arquivar (`ativa = false`) e manter o histórico.
