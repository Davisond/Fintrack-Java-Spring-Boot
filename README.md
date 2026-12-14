# FinTrack

API de finanças pessoais em Java 21 + Spring Boot 4: contas, categorias,
lançamentos e relatório mensal, com login por JWT e PostgreSQL.

## Início rápido

Precisa só de **Docker** (Docker Desktop no Windows/macOS) e **Git**.

```bash
git clone <url-do-repositorio> fintrack && cd fintrack
cp .env.example .env            # troque DB_PASSWORD e JWT_SECRET (openssl rand -base64 48)
docker compose up -d --build    # sobe PostgreSQL + API (a primeira vez demora: baixa e compila)
curl http://localhost:8081/actuator/health   # {"status":"UP",...}
```

- API em `http://localhost:8081/api/v1` (todas as rotas, menos registro e login,
  pedem `Authorization: Bearer <token>`). Roteiro de chamadas: `requests.http`.
- Documentação interativa (Swagger): `http://localhost:8081/swagger-ui.html`, só no
  profile `dev` (o compose sobe em `prod`; use `SPRING_PROFILES_ACTIVE=dev` no `.env`
  para ligar).
- Parar: `docker compose down` (os dados ficam no volume; `down -v` apaga).

**Para desenvolver** (API pela IDE ou pelo Maven, banco no Docker; precisa do JDK 21):
```bash
docker compose up -d postgres   # só o banco, na porta 5433
./mvnw spring-boot:run          # API na 8081, profile dev
./mvnw clean verify             # testes (precisa do Docker ligado: Testcontainers)
bash scripts/verificar.sh       # pipeline completo: testes + Docker + smoke test
```

Arquitetura, decisões e o que eu faria diferente: [`docs/ARQUITETURA.md`](docs/ARQUITETURA.md).
As seções abaixo registram, etapa por etapa, o que foi feito e por quê.

## Etapa 0: setup

**Como rodar:** `./mvnw spring-boot:run` 
 - A api sobe na porta 8081 com 3 exemplos (local da config: application.yml)
 - As chamadas possíveis estão em requests.http (Os UUIDs são gerados sempre que a aplicação reinicia, então o primeiro passo é um GET da lista e copiar um id)
 Endpoints: GET/POST `/api/lancamentos`, GET/PUT/DELETE `/api/lancamentos/{id}`

**O que aprendi sobre o pom.xml:**
- `parent`: herda do Spring Boot as versões e configurações padrão, então não preciso declarar a versão de cada biblioteca.
- `dependencies`: as bibliotecas que o projeto usa (por enquanto, Spring Web e a de testes).
- `build/plugins`: ferramenta que empacota e roda a aplicação Spring Boot.
- `properties`: define a versão do Java (21).
- `groupId` / `artifactId`: identificam o projeto.

## etapa 1: Java puro

### Por que BigDecimal e não Double?
O double para dinheiro guarda números em binário e não resulta exatamente nos valores como 0.1,
No jshel 0.1 + 0.2 daria '0.3000...', se tratando de dinheiro geraria um acúmulo de centavos errados.
O BigDecimal guarda em decimal, a precisão fica correta, a unica desvantagem é usar add e subtract ao invés de + e -

## Diferença de Checked e unchecked
Checked: extend excepton, o compilador obriga quem chama o método a tratar com try/catch ou declarar throws
Unchecked: extends RuntimeException, A exceção sobe na pilha até ser tratada, é o caso de LancamentoNaoEncontradoException

### Genéricos : Resultado<T>
`Resultado<T>` guarda um valor ou uma lista de erros, de modo que, a validação devolta todos os erros juntos, sem lançar exceção, e o compilador confere o tipo do valor.

### equals, hashCode e toString
Um record gera equals, hashCode e toString comparando todos os campos, em uma classe normal sem estes métodos o java comppara pela referência (==), mas dois objetos com mesmo conteúdo não são iguais.
Se dois objetos são iguais precisam ter o mesmo hashCode, se não o HashMap e HashSet dá problema. Prova: IgualdadeTeste.

### Como rodar o Cli
Pelo terminal:

    ./mvnw -q compile
    java -cp target/classes com.example.fintrack.cli.app.Cli

Comandos: `add`, `list`, `remove <id>`, `resumo`, `sair`.
    
## Etapa 2: API Rest em memória

### Por que injeção por constructor
Os campos ficam com final, o objeto nunca existe sem todas as dependencias,
pode ser testado com new com um repositório em memória, as dependencias ficam explicitas na assinatura do constructor 

### O que é o bean e o escopo singleton
Um bean é um objeto criado e gerenciado pelo container do Spring através da notação @Component, @Service, @Repository, @RestController.
O spring cria instancias na própria inicialização e entrega os construtores, sem o Spring teria que ser criado manualmente. 
singleton é o escopo padrão: Existe uma unica instanca de cada bean por aplicação, compartilhada por todas as requisições. por isso beans não devem guardar estado mutável específico por usuário. o @PostConstructor roda uma vez após a criação do bean e injeção de dependências.

## Etapa 3: DTOs, validação e erros

### Por que DTO
O controller nao recebe nem devolve objeto de domínio. LancamentoRequest e LancamentoResponse formam o contrato da API e o dominio pode mudar sem quebrar
* LancamentoRequest: Define exatamente o que o cliente pode mandar(impede injeção de dados, como tentar forçar um id por exemplo);
* LancamentoResponse: Define o que a API devolve pro cliente, escondendo qualquer dado sensível (como logs por ex);
* LancamentoMapper: Como são classes separadas, precisa passar os dados de um para o outro, isso é feito manualmente no mapper;

### Validação
Bean Validation no LancamentoRequest (`@NotBlank`, `@Positive`, `@NotNull`,
`@PastOrPresent`, `@Size`) ativada com `@Valid` no controller. Também foi criado `@ValorMonetario`, é um validador que só aceita 2 casas decimais (por se tratar de dinheiro);

### Versionamento de API
Todos os endpoints ficam com v1. a versão da URL possibilita o lançamento de uma api/v2 sem quebrar v1.

### Documentação da API
Com springdoc-openapi a documentação é gerada. com a aplicação rodando:   
  `./mvnw spring-boot:run`    
 abra no navegador: http://localhost:8081/swagger-ui.html

## Etapa 4: Persistência com JPA e PostgreeSQL

### Entidade separada do domínio
Lancamento é um record que valida no costrutor, a entidade JPA precisa ser uma classe com construtor vazio e campos mutáveis (diferente do record), então foi criado uma entidade separada LancamentoEntity com conversão no adaptador RepositorioJpa, que implementa a interface RepositorioLancamentos. O dominio e o serviço não conhecem o JPA, trocar a persistência não mexeu no serviço. O custo é o código de conversão entre entidade e domínio.

### @Transactional 
Interceptação pelo Proxy: O Spring envolve o bean com um proxy e usa o TransactionInterceptor para abrir a transação antes do método rodar e decidir entre commit ou rollback no final.

### Queries observadas (show-sql)
Com o show-sql ativo e o UUID gerado na aplicação antes de persistir, o log das requisições exibe:
- **GET da lista:** 1 `select` na tabela `lancamento` (`select ... from lancamento`).
- **POST (criação):** 1 `select` por `id` (`where id = ?`) seguido de 1 `insert into lancamento`. O `select` extra ocorre porque, como o `id` já vem preenchido pela aplicação em vez de ser gerado pelo banco, o Spring Data JPA/Hibernate não assume de cara que a entidade é nova e consulta o banco antes de gravar (merge).
- **PUT:** `select` seguido de `update` no registro existente.
- **DELETE:** `select` de verificação seguidos de `delete`.

### Como rodar
1. Copie `.env.example` para `.env` e troque a senha.
2. Suba o banco: `docker compose up -d` (espere ficar `healthy`).
3. Rode a aplicação: `./mvnw spring-boot:run` (porta 8081).

O PostgreSQL do contêiner fica exposto na porta **5433** do computador, para
não colidir com um PostgreSQL instalado localmente (porta 5432).
O schema é criado pelo Flyway (`src/main/resources/db/migration`) e o
Hibernate só valida (`ddl-auto: validate`).
`./mvnw clean verify` precisa do banco de pé até a Etapa 6 (Testcontainers).

### Senha
A senha do banco vem do `.env`, que está no `.gitignore`. O repositório
guarda apenas o formato de exemplo `.env.example`.

## Etapa 5: relacionamentos, consultas e paginação

Endpoints (todos sob `/api/v1`):
- `/categorias`, `/contas`, `/lancamentos`: CRUD (excluir item em uso devolve 409)
- `GET /lancamentos?contaId=&categoriaId=&tipo=&de=&ate=&page=&size=&sort=`
- `GET /relatorios/mensal?ano=&mes=`
- `GET /contas` e `GET /contas/{id}` incluem o `saldoAtual` calculado

Migrations: V1 (lancamento), V2 (categoria), V3 (conta), V4 (chaves
estrangeiras, com migração dos dados existentes) e V5 (índice).

Na etapa anterior o `Lancamento` era um record de domínio com uma entidade JPA separada e um adaptador separado. Na etapa 5 o modelo precisa de chaves estrangeiras, filtros, paginação, consultas agregadas e controle de n+1 (recursos do Spring Data/Jpa), manter a separação obrigaria fazer isso em todas as camadas, então, `Lancamento` vai virar entidade JPA igual `categoria` e `conta`.

### Integridade: excluir item em uso devolve 409
Categorias e contas ligadas a lançamentos não podem ser excluídas. Em vez
de consultar "está em uso?" antes de apagar (o que deixa uma brecha entre a
consulta e o delete), a chave estrangeira do banco é a autoridade, e a
violação é traduzida em 409 Conflict (Problem Details) no
`TratadorDeErros`. O `flush()` no serviço faz o erro ocorrer dentro do
método. A mensagem técnica vai para o log; a resposta é genérica.

### Filtros e paginação
`GET /api/v1/lancamentos` aceita `contaId`, `categoriaId`, `tipo`, `de` e
`ate` (opcionais, combináveis) e `page`, `size` (máximo 100) e `sort`. Os
filtros usam uma `Specification` que só inclui no WHERE os filtros
preenchidos. A resposta é um `PaginaResponse` (contrato próprio, em vez de
serializar o `Page` do Spring). A ordenação só aceita campos conhecidos
(`data`, `valor`, `descricao`, `tipo`), para um campo inválido virar 400 e
não 500.

### Problema N+1
Com `conta` e `categoria` em `LAZY`, listar 20 lançamentos (cada um com uma
categoria diferente) gerou 23 consultas: 1 para os lançamentos, 1 de count e
uma para cada conta/categoria lida ao montar o DTO (1 de conta, 20 de
categoria). Correção: `@EntityGraph` nos métodos `findAll(spec, pageable)` e
`findById` do `LancamentoRepository`, que traz conta e categoria no mesmo
SELECT (join). Depois: 2 consultas (o select com join e o count).
O `LAZY` continua sendo o padrão das entidades; o join é pedido apenas nas
consultas que precisam do dado.

### Relatório mensal
`GET /api/v1/relatorios/mensal?ano=&mes=` devolve total de receitas, total
de despesas e total por categoria. A agregação é feita no banco, com `SUM`
e `GROUP BY` em consultas JPQL do `LancamentoRepository`; o serviço só
valida o período e monta a resposta. Somar em Java exigiria trazer todos os
lançamentos do mês pela rede. Conferido contra uma soma feita direto no
PostgreSQL (psql) e contra uma conta à mão sobre os dados de exemplo.   

### Saldo da conta
`saldoInicial` é um dado cadastrado; `saldoAtual` é calculado a cada consulta
(saldo inicial + receitas - despesas) e não existe como coluna, então não
fica desatualizado e não pode ser editado pela API (o `ContaRequest` não tem
esse campo). Os totais por conta e tipo vêm de uma única consulta agrupada
(`SUM ... GROUP BY`), de modo que listar N contas custa 2 consultas, e não
N+1. Conferido contra o mesmo cálculo em SQL puro.

### Índice `idx_lancamento_conta_data` (V5)
Índice em `lancamento (conta_id, data)`. Acelera a consulta mais comum da
API: lançamentos de uma conta em um período, ordenados por data
(`GET /lancamentos?contaId=&de=&ate=`) e o filtro por conta do cálculo de
saldo. O PostgreSQL não indexa chaves estrangeiras automaticamente, então
sem ele a consulta lia a tabela inteira. A ordem importa: `conta_id`
(igualdade) antes de `data` (intervalo e ordenação). Medido com
`EXPLAIN (ANALYZE)` sobre 200 mil lançamentos em 20 contas:

| | Antes (sem índice) | Depois (com índice) |
|---|---|---|
| Estratégia | `Parallel Seq Scan` + `Sort` + `Gather Merge` | `Index Scan Backward` |
| Linhas lidas da tabela | ~200 mil (descartou ~99,9 mil por worker) | 20 |
| Custo estimado | 5549,91 | 93,11 |
| Execution Time | 909,233 ms | 0,055 ms |

A medição "antes" inclui ~830 ms de inicialização do worker paralelo (na
primeira execução, com cache frio); a varredura em si levou cerca de 6 ms
por worker. Mesmo descontando isso, o plano com índice lê só as 20 linhas
pedidas, já em ordem decrescente de data (`Index Scan Backward`), sem
precisar ordenar. O custo do índice: um pouco mais de espaço e de trabalho
a cada escrita em `lancamento`.

## Etapa 6: testes

Os testes ficam em `src/test/java`, no mesmo pacote da classe testada
(`com.example.fintrack.conta.ContaServicoTest` testa
`com.example.fintrack.conta.ContaServico`). Assim o teste enxerga métodos
sem `public`, como o `ContaServico.calcularSaldo`. São três níveis, do mais
rápido ao mais completo:

| Nível | Ferramenta | Classes | Sobe o quê |
|---|---|---|---|
| Unitário | JUnit 5 + Mockito + AssertJ | `*ServicoTest`, `*RequestTest`, `DadosDeExemploTest`, `ValorMonetarioValidatorTest`, `TratadorDeErrosTest`, `PaginaResponseTest` | Nada (sem Spring, sem banco) |
| Fatia web | `@WebMvcTest` + `MockMvc` + `@MockitoBean` | `*ControllerTest` | Só a camada web; o serviço é um mock |
| Fatia de dados | `@DataJpaTest` + Testcontainers | `LancamentoRepositoryTest`, `ContaRepositoryTest` | JPA + Flyway + PostgreSQL real |
| Integração | `@SpringBootTest` + `@Testcontainers` + `@ServiceConnection` | `LancamentoIntegracaoTest`, `FintrackApplicationTests` | A aplicação inteira + PostgreSQL real |

Total: 123 testes. Os nomes descrevem o comportamento esperado
(`deveRetornar409AoExcluirContaComLancamentos`), e as verificações usam
`assertThat` do AssertJ, que lê como uma frase
(`assertThat(...).isEqualByComparingTo("1349.10")`, que compara `BigDecimal`
pelo valor, então `1349.1` e `1349.10` contam como iguais) e mostra o valor
esperado e o recebido quando falha.

### Testes unitários (serviços)
`@ExtendWith(MockitoExtension.class)` liga o Mockito no JUnit, sem Spring.
`@Mock` cria um dublê do repositório (ou de outro serviço), e `@InjectMocks`
cria o serviço de verdade passando esses dublês no construtor. Com
`when(...).thenReturn(...)` o teste define o que o repositório "responde"; com
`verify(...)` confere se o serviço chamou o que devia (por exemplo,
`verify(repositorio, never()).save(any())` quando a conta não existe). Cada
teste roda em milissegundos, porque não há banco nem contexto do Spring.

### Fatia web (controllers)
`@WebMvcTest(LancamentoController.class)` sobe só a parte web do Spring:
o controller, a conversão de JSON, a validação (`@Valid`) e o
`TratadorDeErros`. O serviço entra como `@MockitoBean`, um mock registrado no
contexto do Spring. O `MockMvc` simula requisições HTTP sem abrir porta, e o
`jsonPath("$.valor")` lê campos da resposta. Assim se testa o contrato da API
(status, JSON, formato `application/problem+json` dos erros) sem depender da
regra de negócio.

### Fatia de dados (repositórios)
`@DataJpaTest` sobe só o JPA: entidades, repositórios e Flyway. Cada teste
roda dentro de uma transação que é desfeita no fim, então um teste não vê os
dados do outro. Com `@Import(TestcontainersConfig.class)` o banco é um
PostgreSQL real, e não um banco em memória, porque as consultas do projeto
(`Specification` dos filtros, `SUM`/`GROUP BY` do relatório e do saldo, o
índice da V5) precisam ser testadas no mesmo banco que roda em produção.

O `TestcontainersConfig` declara o container como um `@Bean`:
```java
@Bean
@ServiceConnection
PostgreSQLContainer postgres() {
    return new PostgreSQLContainer("postgres:16");
}
```
O `@ServiceConnection` faz o Spring ler a URL, o usuário e a senha do
container e usá-los no lugar do `spring.datasource` do `application.yml`.

### Integração de ponta a ponta
O `LancamentoIntegracaoTest` usa `@SpringBootTest` (a aplicação inteira),
`@AutoConfigureMockMvc` (para fazer requisições) e `@Testcontainers` com um
campo `@Container @ServiceConnection static PostgreSQLContainer`: o JUnit
liga o container antes dos testes da classe e desliga no fim. O teste
percorre o fluxo completo por HTTP: cria conta, categoria e lançamentos,
busca por id, filtra por conta e tipo, confere o saldo calculado no banco,
exclui e confirma o 404. Outro teste confere que excluir uma conta em uso
devolve 409, regra garantida pela chave estrangeira do PostgreSQL. Cada teste
cria os próprios dados e filtra pelo id deles, então o resultado não depende
da ordem de execução nem dos dados de exemplo.

### Como rodar
```bash
./mvnw clean verify                        # todos os testes + cobertura
./mvnw test -Dtest=LancamentoServicoTest   # uma classe só
```
**É preciso ter o Docker ligado** (Docker Desktop). Os testes de dados e de
integração sobem sozinhos um container `postgres:16`; não é preciso subir o
`docker compose` nem ter `.env`. Sem Docker, esses testes falham com
`Could not find a valid Docker environment`.

### Cobertura (JaCoCo)
O plugin `jacoco-maven-plugin` tem três execuções no `pom.xml`:
- `prepare-agent`: liga um agente na JVM dos testes que registra quais linhas
  foram executadas;
- `report` (fase `verify`): gera o relatório em `target/site/jacoco/index.html`;
- `check` (fase `verify`): falha o build se as classes `*Servico` tiverem
  menos de 70% das linhas cobertas (`<counter>LINE</counter>`,
  `<minimum>0.70</minimum>`).

Medido: 100% das linhas nos quatro serviços (90 de 90). Cobertura mostra o que
foi **executado**, não o que foi **verificado**; para isso existe a mutação
manual.

### Mutação manual
Uma mutação é uma alteração proposital em uma regra, para confirmar que algum
teste percebe a mudança. Depois de cada uma, o código é revertido.

| Mutação | Onde | Teste que detecta |
|---|---|---|
| `mes > 12` vira `mes >= 12` (dezembro seria recusado) | `RelatorioServico` | `RelatorioServicoTest.deveConsultarOPeriodoDoPrimeiroAoUltimoDiaDoMes`, no caso de dezembro |
| Saldo invertido: receita subtrai, despesa soma | `ContaServico.calcularSaldo` | 4 testes do `ContaServicoTest` e o `LancamentoIntegracaoTest` (esperado 889.10, recebido 1110.90) |

### Ciclo vermelho → verde: dados de exemplo
O `DadosDeExemplo` popula o banco na inicialização (`@PostConstruct`) só quando
ainda não há lançamentos:
```java
if (lancamentos.temLancamentos()) {
    return;
}
```
O `DadosDeExemploTest` cobre os dois caminhos: com o banco vazio, cria 1 conta,
3 categorias e 3 lançamentos; com lançamentos existentes, não cria nada
(`verifyNoInteractions`). Para provar que o teste detecta erro, a condição foi
invertida (`!lancamentos.temLancamentos()`): os 2 testes ficaram vermelhos
("Wanted but not invoked"). Com a condição correta, voltaram a passar.


## Etapa 7: segurança (usuários e JWT)

A API passou a ter usuários. Cada usuário se registra, faz login, recebe um
token JWT e só enxerga e altera as **próprias** contas e lançamentos. Os
arquivos novos ficam nos pacotes `usuario/` (entidade e repositório), `auth/`
(registro, login e geração do token) e `config/` (`SegurancaConfig` e
`JwtPropriedades`).

### Fluxo: registro, login e token
1. `POST /api/v1/auth/registro` com `{"email", "senha"}` cria o usuário e
   devolve `201` com `{"id", "email"}`. A senha **nunca** volta na resposta.
2. `POST /api/v1/auth/login` confere a senha e devolve
   `{"token", "tipo": "Bearer", "expiraEmSegundos": 3600}`.
3. As demais requisições mandam o cabeçalho
   `Authorization: Bearer <token>`. Sem token, ou com token inválido, a
   resposta é `401` com o cabeçalho `WWW-Authenticate: Bearer`.

O token é gerado pelo `TokenServico` com o `JwtEncoder` do Spring Security
(algoritmo HS256, assinatura com uma chave secreta). Ele carrega:

| Claim | Valor | Para quê |
|---|---|---|
| `iss` | `fintrack` | quem emitiu |
| `sub` | id (UUID) do usuário | identifica o dono das requisições |
| `email` | e-mail do usuário | informativo |
| `iat` / `exp` | emissão e expiração (1 hora) | token vencido é recusado |

Quem confere o token em cada requisição é o próprio Spring Security
(`oauth2ResourceServer().jwt()` + `JwtDecoder`): ele valida a assinatura e a
expiração antes de a requisição chegar ao controller. O controller recebe o
`Authentication` e lê o id do usuário com `UsuarioLogado.id(autenticacao)`,
que converte o `sub` do token em `UUID`.

### Senhas
A senha é guardada como hash **BCrypt** (`PasswordEncoder` no
`SegurancaConfig`), algo como `$2a$10$...`. O BCrypt é lento de propósito e
usa um sal aleatório por senha, o que torna caro testar senhas em massa caso o
banco vaze. Regras do registro: e-mail válido (até 254 caracteres, guardado em
minúsculas e sem espaços) e senha de 8 a 72 caracteres (72 é o limite que o
BCrypt considera). E-mail repetido devolve `409`.

No login, e-mail inexistente e senha errada dão a **mesma** resposta (`401`,
"E-mail ou senha inválidos"). Quando o e-mail não existe, o `AuthServico`
ainda compara a senha com um hash falso, para que as duas situações levem o
mesmo tempo. Assim ninguém descobre, pela mensagem ou pelo tempo de resposta,
quais e-mails estão cadastrados.

### Configuração de segurança (`SegurancaConfig`)
A configuração é um `@Bean SecurityFilterChain`:
- **Sessão `STATELESS`:** o servidor não guarda sessão; cada requisição se
  identifica pelo token.
- **CSRF desligado:** o ataque CSRF depende de o navegador mandar um cookie de
  sessão sozinho. Esta API não usa cookie (o token vai num cabeçalho que só o
  cliente põe), então a proteção não tem o que proteger.
- **Rotas públicas, a lista mínima:** `POST /api/v1/auth/registro`,
  `POST /api/v1/auth/login`, `GET /actuator/health` e o Swagger
  (`/swagger-ui.html`, `/swagger-ui/**`, `/v3/api-docs/**`). Todo o resto
  exige token (`anyRequest().authenticated()`).

### Segredo do JWT
A chave que assina os tokens vem da variável de ambiente `JWT_SECRET`
(`fintrack.jwt.segredo: ${JWT_SECRET}` no `application.yml`), definida no
`.env`, que fica fora do Git. O `.env.example` traz só um texto de exemplo.
O record `JwtPropriedades` (`@ConfigurationProperties("fintrack.jwt")`)
recusa segredos com menos de 32 bytes, o mínimo para HS256: sem um segredo
válido, a aplicação nem sobe. Para gerar um segredo:
```bash
openssl rand -base64 48
```

### Cada usuário só vê o que é seu
A migration **V6** cria a tabela `usuario`, e a **V7** liga cada conta a um
dono (`conta.usuario_id`, chave estrangeira e índice). O lançamento pertence
ao usuário por meio da conta, então não precisou de coluna nova.

Todas as consultas filtram pelo usuário do token:
- busca por id: `findByIdAndUsuarioId` (conta) e
  `findByIdAndContaUsuarioId` (lançamento);
- listas: `findByUsuarioId` (contas) e a `Specification`
  `LancamentoSpecs.doUsuario(usuarioId)`, sempre combinada com os filtros da
  pesquisa;
- relatório e saldo: as consultas agrupadas ganharam
  `where l.conta.usuario.id = :usuarioId`.

Criar um lançamento ou movê-lo de conta também passa por
`ContaServico.buscar(usuarioId, contaId)`, então ninguém lança na conta de
outra pessoa.

**Recurso de outro usuário devolve `404`, não `403`.** Um `403` ("existe, mas
não é seu") confirmaria que aquele id existe. Com `404`, recurso de outro
usuário e recurso inexistente são indistinguíveis.

As **categorias** continuam compartilhadas entre todos os usuários: são uma
lista de classificação (Alimentação, Transporte...), sem dado financeiro.

**Dados que já existiam:** como `usuario_id` é obrigatório, a V7 cria um
usuário técnico "legado" (`Usuario.ID_LEGADO`, e-mail
`legado@fintrack.local`) e atribui a ele as contas antigas. A senha desse
usuário não é um hash BCrypt, então não há como fazer login com ele. Os dados
de exemplo (`DadosDeExemplo`) também são criados em nome dele.

### Testes de segurança
Total: 150 testes; cobertura de 100% das linhas nos seis serviços.

- **`SegurancaWebTest`** (`@WebMvcTest` com o `SegurancaConfig` real): sem
  token → `401` com `WWW-Authenticate: Bearer`; token válido → `200` e o
  serviço recebe o id do `sub`; token expirado, assinado com outro segredo,
  com a assinatura adulterada ou malformado → `401`, sem o serviço ser
  chamado. Os tokens são gerados pelo próprio `TokenServico`, com um relógio
  fixo (`Clock.fixed`) para controlar a expiração.
- **`TokenServicoTest`** e **`AuthServicoTest`**: claims do token, hash da
  senha, e-mail normalizado, e-mail repetido e as duas falhas de login.
- **Testes de controller:** o `UsuarioLogadoNosTestesWeb` importa o
  `SegurancaConfig` e acrescenta um `jwt()` (do `spring-security-test`) a
  toda requisição do `MockMvc`, então os controllers são testados com as
  regras de segurança ligadas e um usuário fixo.
- **Repositórios** (`ContaRepositoryTest`, `LancamentoRepositoryTest`): um
  segundo usuário com dados próprios prova que os filtros por dono funcionam
  no PostgreSQL real.
- **`LancamentoIntegracaoTest`**: registra e faz login de verdade pela API.
  O teste `usuarioNaoDeveVerNemAlterarDadosDeOutroUsuario` cria dados da Ana
  e confere que o Bruno recebe `404` ao buscar, alterar, excluir e ao lançar
  na conta dela, que as listas e o relatório dele vêm vazios e que os dados
  da Ana continuam intactos.

Os testes não usam o `.env`: o
`src/test/resources/application.properties` define um segredo **falso**,
só para testes. É um `.properties`, e não um `.yml`, porque um
`application.yml` em `src/test/resources` esconderia o `application.yml`
principal.

### Como verificar na mão
Com o `.env` contendo `JWT_SECRET`, o banco de pé (`docker compose up -d`) e a
aplicação rodando (`./mvnw spring-boot:run`):
```bash
# sem token: 401
curl -i http://localhost:8081/api/v1/contas

# registro e login
curl -i -X POST http://localhost:8081/api/v1/auth/registro \
  -H "Content-Type: application/json" \
  -d '{"email":"ana@exemplo.com","senha":"senha-forte-123"}'
curl -s -X POST http://localhost:8081/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"ana@exemplo.com","senha":"senha-forte-123"}'

# com o token: 200
TOKEN=<token devolvido pelo login>
curl -i http://localhost:8081/api/v1/contas -H "Authorization: Bearer $TOKEN"
```
Para conferir o isolamento: registrar um segundo usuário, fazer login com ele
e pedir `GET /api/v1/contas/{id}` com o id de uma conta da Ana: a resposta é
`404`.


## Etapa 8: configuração e observabilidade

A aplicação passou a se comportar de forma diferente em cada ambiente e a
mostrar o que está fazendo: saúde, métricas e logs que dá para seguir
requisição por requisição. Os arquivos novos ficam em `config/`
(`FintrackPropriedades`, `PaginacaoConfig`), no pacote novo
`observabilidade/` (`RequestIdFiltro`, `BancoHealthIndicator`) e em
`src/main/resources` (um `application-*.yml` por profile).

### Profiles
O `application.yml` tem o que vale para todos os ambientes; cada profile
acrescenta ou sobrescreve só o que muda:

| Profile | Arquivo | Quando | O que muda |
|---|---|---|---|
| `dev` | `application-dev.yml` | padrão (`spring.profiles.default: dev`) | logs da aplicação em DEBUG, SQL no log (`org.hibernate.SQL: DEBUG`, formatado), detalhes do health sem token |
| `test` | `application-test.yml` | testes (ativado em `src/test/resources/application.properties`) | só WARN e os logs INFO da aplicação, para a saída do build ficar legível |
| `prod` | `application-prod.yml` | `SPRING_PROFILES_ACTIVE=prod` | logs em INFO, nenhum SQL, health sem detalhes (nem com token), Swagger desligado, erros do servidor sem stack trace nem mensagem |

O SQL do `dev` sai pelo logger `org.hibernate.SQL`, e não pelo `show-sql`:
assim ele aparece com data, nível e `requestId`, como as outras linhas. Os
valores dos parâmetros (logger `org.hibernate.orm.jdbc.bind`) ficam
desligados de propósito: mostrariam e-mails, hashes de senha e valores.

Medido, com o mesmo `GET` e o mesmo `POST`:
- `dev`: 11 linhas `org.hibernate.SQL` no log; health com `versaoDoSchema`,
  espaço em disco etc.
- `prod`: 0 linhas de SQL e 0 linhas DEBUG; health só com
  `"status": "UP"` por componente, mesmo com token; `/swagger-ui.html` e
  `/v3/api-docs` devolvem `404`.

### Configuração tipada (`FintrackPropriedades`)
Todas as configurações próprias da aplicação ficam num único record,
`@ConfigurationProperties(prefix = "fintrack")`, com um record aninhado
por assunto:

```yaml
fintrack:
  jwt:
    segredo: ${JWT_SECRET}
    expiracao: 1h
  paginacao:
    tamanho-maximo: 100
  relatorio:
    meses-retroativos-maximos: 60
```

| Propriedade | Regra | Quem usa |
|---|---|---|
| `jwt.segredo` | `@NotBlank`, `@Size(min = 32)` | `SegurancaConfig` (chave do HS256) |
| `jwt.expiracao` | `@NotNull`, `@DurationMin(seconds = 1)` | `TokenServico` e `AuthServico` (`expiraEmSegundos`) |
| `paginacao.tamanho-maximo` | `@Min(1)` | `PaginacaoConfig` |
| `relatorio.meses-retroativos-maximos` | `@Min(1)` | `RelatorioServico` |

O `@Validated` confere essas anotações **na inicialização**; o `@Valid` em
cada record aninhado faz a validação descer até os campos dele. Um valor
inválido impede a aplicação de subir, em vez de causar erro só quando alguém
usar a funcionalidade:

```
$ FINTRACK_PAGINACAO_TAMANHOMAXIMO=-1 java -jar target/fintrack-0.0.1-SNAPSHOT.jar
APPLICATION FAILED TO START
Binding to target com.example.fintrack.config.FintrackPropriedades failed:
    Property: fintrack.paginacao.tamanhoMaximo
    Value: "-1"
```

Decisões:
- **O `JwtPropriedades` da Etapa 7 foi absorvido** pelo `FintrackPropriedades`
  (`fintrack.jwt.validade` virou `fintrack.jwt.expiracao`, nome pedido pela
  trilha). A regra dos 32 bytes passou do construtor do record para o Bean
  Validation: como todo caractere ocupa ao menos 1 byte em UTF-8, exigir 32
  caracteres garante os 32 bytes.
- **Não havia `@Value` para trocar.** Desde a Etapa 7 a configuração do JWT
  já era tipada; agora todo `fintrack.*` é (`git grep -n "@Value" -- src/main`
  não retorna nada).
- **O limite de página saiu do `spring.data.web.pageable.max-page-size`.** A
  `PaginacaoConfig` declara um `PageableHandlerMethodArgumentResolverCustomizer`
  que lê `fintrack.paginacao.tamanho-maximo`. Por declarar esse bean, ela
  substitui o que o Spring Boot montaria a partir de `spring.data.web.pageable.*`
  (o do Boot é `@ConditionalOnMissingBean`).
- **Regra nova no relatório:** `GET /api/v1/relatorios/mensal` recusa (`400`)
  meses mais antigos que `meses-retroativos-maximos` (60) antes do mês atual.
  O "hoje" vem do `Clock` injetado, então o teste usa um relógio parado em
  13/12/2026 e confere a fronteira: com limite de 24, 12/2024 passa e
  11/2024 é recusado.
- O registro (`@EnableConfigurationProperties`) fica na `FintrackApplication`.
  Os testes de fatia (`@WebMvcTest`, `@DataJpaTest`) sempre carregam a classe
  principal, então a configuração tipada existe neles também.

### Actuator
Expostos: `health`, `info` e `metrics`
(`management.endpoints.web.exposure.include`).

| Endpoint | Acesso | O que mostra |
|---|---|---|
| `/actuator/health` | público | status geral e de cada componente; detalhes só com token (`show-details: when-authorized`), ou sempre no `dev`, ou nunca no `prod` |
| `/actuator/info` | público | nome e versão do build (goal `build-info` do `spring-boot-maven-plugin`) e versão do Java |
| `/actuator/metrics` | **token** (401 sem) | métricas da JVM, do Tomcat, do HikariCP, das requisições HTTP e a `fintrack.lancamentos.criados` |

O `health` é público porque quem o consulta são orquestradores e
balanceadores (o `HEALTHCHECK` do Docker na Etapa 9), que não têm token. O
`metrics` expõe números internos (uso de memória, conexões, volume de
requisições) e fica protegido: ele cai no `anyRequest().authenticated()` do
`SegurancaConfig`.

**Health indicator customizado (`BancoHealthIndicator`):** aparece como o
componente `banco` (nome do bean sem o sufixo `HealthIndicator`). O `db` do
Spring Boot só testa a conexão; o `banco` consulta a
`flyway_schema_history` e informa a versão da última migration aplicada, o
que confirma que o schema existe e está na versão certa. Se a consulta lançar
exceção, o `AbstractHealthIndicator` responde `DOWN`, e o status geral vira
`DOWN` (HTTP 503).

```json
{"status":"UP","components":{"banco":{"status":"UP","details":{"versaoDoSchema":"7"}}, "db":{...}, ...}}
```

### Logs e `requestId`
O `RequestIdFiltro` (um `OncePerRequestFilter`) roda **antes de todos os
outros filtros** (`@Order(Ordered.HIGHEST_PRECEDENCE)`), inclusive os do
Spring Security, e:
1. gera um UUID para a requisição, ou reaproveita o cabeçalho `X-Request-Id`
   enviado pelo cliente, desde que tenha só letras, números e hífen (até 64).
   Sem esse filtro de caracteres, alguém poderia mandar uma quebra de linha e
   forjar linhas falsas no log;
2. coloca o id no **MDC** (*Mapped Diagnostic Context*), um mapa por thread que
   o Logback lê ao escrever cada linha;
3. devolve o id no cabeçalho `X-Request-Id` da resposta: quem reportar um erro
   pode informar o id para achar os logs;
4. no fim, escreve uma linha por requisição (método, caminho, status e
   duração) e **remove** o id do MDC. A thread volta para o pool do Tomcat e
   vai atender outra requisição; se o id ficasse, apareceria nos logs dela.

O padrão de log ganhou o trecho `logging.pattern.correlation: "[%X{requestId:-}] "`,
que o Spring Boot insere em toda linha. Todas as linhas de uma mesma
requisição, de qualquer classe, saem com o mesmo id (fora de uma requisição,
como na inicialização, o trecho sai vazio: `[]`):

```
INFO  [verificacao-etapa8b] org.hibernate.SQL                   : insert into lancamento ...
DEBUG [verificacao-etapa8b] c.e.f.lancamento.LancamentoServico  : Lançamento criado: id=cc3f3f4b-..., tipo=DESPESA
INFO  [verificacao-etapa8b] c.e.f.observabilidade.RequestIdFiltro : POST /api/v1/lancamentos -> 201 (44 ms)
```

**Níveis usados:** `DEBUG` para o detalhe do que o serviço fez (lançamento
criado), `INFO` para eventos normais que vale guardar (requisição atendida,
usuário registrado, login), `WARN` para algo esperado mas que merece atenção
(login recusado; muitos seguidos indicam ataque), `ERROR` para falha
inesperada (o 500 do `TratadorDeErros`).

**O que nunca vai para o log:** senha, token e dados pessoais. Os logs
registram só ids (do usuário, do lançamento) e o tipo do lançamento; nunca
e-mail, descrição ou valor. O `RequestIdFiltro` registra só o caminho, sem a
query string e sem cabeçalhos (o `Authorization` leva o token). Verificado:
depois de registro, login, criação de conta, categoria e lançamento, a busca
no log pela senha, pelo token, pelo e-mail, pela palavra `Bearer` e pela
descrição do lançamento retornou **0 ocorrências** em todos.

### Métrica `fintrack.lancamentos.criados`
O `LancamentoServico` recebe o `MeterRegistry` do Micrometer e, a cada
lançamento gravado, incrementa um contador com a tag `tipo` (`RECEITA` ou
`DESPESA`). O `Counter.builder(...).register(...)` devolve o mesmo contador
se ele já existir, então chamar a cada criação não cria contadores repetidos.
Se a conta não existir ou for de outro usuário, a exceção sai antes do
incremento e nada é contado.

```bash
curl -s "localhost:8081/actuator/metrics/fintrack.lancamentos.criados?tag=tipo:DESPESA" \
  -H "Authorization: Bearer $TOKEN"
# antes do primeiro lançamento: 404 (o contador ainda não existe)
# depois de 1 POST: "measurements":[{"statistic":"COUNT","value":1.0}]
```

O contador conta desde que a aplicação subiu (zera ao reiniciar): é uma
medida de ritmo, não um total histórico, que continua vindo do banco.

### Graceful shutdown
`server.shutdown: graceful` e `spring.lifecycle.timeout-per-shutdown-phase: 20s`:
ao receber SIGTERM, a aplicação para de aceitar conexões novas, espera até
20 segundos as requisições em andamento terminarem e só então fecha o banco.

**Como foi testado:** no Windows não existe SIGTERM de verdade (o `kill` do
Git Bash encerra o processo à força), então o jar rodou num container Linux
(`eclipse-temurin:21-jre`) ligado ao PostgreSQL do compose. Uma requisição
"lenta" foi simulada com `curl --limit-rate 25`, que envia o corpo do `POST`
a 25 bytes por segundo, e o `docker stop` (que manda SIGTERM) foi dado 2
segundos depois. Resultado:
- a requisição lenta terminou com **`201`**, depois do SIGTERM;
- uma requisição nova, feita durante o desligamento, foi recusada;
- o log terminou com `GracefulShutdown : Graceful shutdown complete` e só
  depois o fechamento do JPA e do pool de conexões.

Sem o graceful, a requisição em andamento seria cortada e o cliente não
saberia se o lançamento foi gravado. Na Etapa 9 o teste fica mais simples:
o `docker compose stop` manda o mesmo SIGTERM.

### Variáveis de ambiente

| Variável | Para quê | Padrão | Obrigatória |
|---|---|---|---|
| `DB_PASSWORD` | senha do PostgreSQL | nenhum | sim |
| `JWT_SECRET` | segredo que assina os tokens (mínimo 32 caracteres; gere com `openssl rand -base64 48`) | nenhum | sim |
| `DB_NAME` | nome do banco | `fintrack` | não |
| `DB_USER` | usuário do banco | `fintrack` | não |
| `SPRING_PROFILES_ACTIVE` | `dev` ou `prod` | `dev` | não |
| `SPRING_DATASOURCE_URL` | URL completa do banco (ex.: outro host ou porta) | `jdbc:postgresql://localhost:5433/${DB_NAME}` | não |
| `FINTRACK_JWT_EXPIRACAO` | validade do token (`30m`, `1h`...) | `1h` | não |
| `FINTRACK_PAGINACAO_TAMANHOMAXIMO` | maior `size` de página | `100` | não |
| `FINTRACK_RELATORIO_MESESRETROATIVOSMAXIMOS` | quantos meses para trás o relatório aceita | `60` | não |

As quatro primeiras podem ficar no `.env` (lido pelo
`spring.config.import`). As demais são variáveis do sistema operacional (ou
do `docker compose`, na Etapa 9): o Spring só converte nomes como
`SPRING_PROFILES_ACTIVE` em `spring.profiles.active` quando eles vêm do
ambiente do sistema, não de um arquivo.

### Testes da etapa
Total: 175 testes (eram 150); cobertura de 100% das linhas nos seis
serviços (146 de 146).

- **`FintrackPropriedadesTest`**: usa o `ApplicationContextRunner`, que sobe
  um contexto Spring mínimo, só com a configuração tipada, em milissegundos e
  sem banco. Valores válidos são lidos; tamanho de página `-1` ou `0`, meses
  retroativos `-3`, expiração `-1h`, segredo curto ou ausente impedem a
  subida (`hasFailed()`, causa `BindValidationException`).
- **`RequestIdFiltroTest`** (unitário, com `MockHttpServletRequest`): o id
  está no MDC durante a requisição e volta no cabeçalho; ids diferentes por
  requisição; o id do cliente é reaproveitado quando seguro e ignorado com
  quebra de linha, espaço, vazio ou mais de 64 caracteres; o MDC fica limpo
  mesmo quando a requisição lança exceção.
- **`BancoHealthIndicatorTest`** (`JdbcTemplate` mockado): `UP` com a versão
  do schema; `DOWN` quando o banco não responde.
- **`LancamentoServicoTest`**: o contador conta 2 despesas e 1 receita, e não
  conta nada quando a conta é de outro usuário. O serviço passou a ser
  montado à mão no `@BeforeEach` (e não com `@InjectMocks`), com um
  `SimpleMeterRegistry`, um registro de métricas de verdade em memória.
- **`RelatorioServicoTest`**: a fronteira dos meses retroativos, com relógio
  fixo.
- **`ObservabilidadeIntegracaoTest`** (`@SpringBootTest` + Testcontainers;
  as rotas do Actuator não existem num `@WebMvcTest`): health público com o
  componente `banco` e sem detalhes; com token, `versaoDoSchema` = `7`; info
  público; metrics `401` sem token e `200` com; o contador sobe 1 depois de
  um `POST` real; toda resposta tem `X-Request-Id`, até um `401`.

**Mutação manual:** no `RelatorioServico`, `minusMonths(mesesRetroativosMaximos)`
virou `minusMonths(mesesRetroativosMaximos + 1)` (um mês a mais aceito). O
teste `deveRejeitarMesAlemDoLimiteDeMesesRetroativosSemConsultarOBanco` falhou;
o código foi revertido.

### Como verificar na mão
Com o banco de pé e a aplicação rodando (o bloco **PARTE 8** do
`requests.http` faz o mesmo pelo VS Code):
```bash
curl -s localhost:8081/actuator/health                        # UP, com "banco"
curl -s localhost:8081/actuator/info                          # build e java
curl -i localhost:8081/actuator/metrics                       # 401
curl -i localhost:8081/api/v1/contas -H "X-Request-Id: teste-1"
# resposta com X-Request-Id: teste-1; no log: "[teste-1] ... GET /api/v1/contas -> 401"

SPRING_PROFILES_ACTIVE=prod ./mvnw spring-boot:run            # sem SQL, sem DEBUG, sem Swagger
FINTRACK_PAGINACAO_TAMANHOMAXIMO=-1 ./mvnw spring-boot:run    # APPLICATION FAILED TO START
```



## Etapa 9: entrega final

Objetivo: qualquer pessoa clona o repositório e roda o projeto com um comando
(ver **Início rápido**, no topo). Arquivos novos: `Dockerfile`, `.dockerignore`,
`scripts/verificar.sh`, `.github/workflows/ci.yml` e `docs/ARQUITETURA.md`; o
`docker-compose.yml` ganhou o serviço da API.

### Dockerfile (multi-stage)
Dois estágios:
1. **build** (`eclipse-temurin:21-jdk-alpine`): baixa as dependências, empacota o jar
   (`-DskipTests`: os testes rodam no `verify` do script e da CI, porque os de integração
   precisam de Docker, que não existe dentro do build) e separa o jar em camadas
   (`java -Djarmode=tools ... extract --layers`).
2. **execução** (`alpine:3.22`): só o JRE e a aplicação. O JDK, o Maven, o código-fonte e
   o cache de dependências ficam no estágio 1.

| Exigência | Como foi atendida |
|---|---|
| Imagem enxuta (< 300 MB) | JRE montado com **jlink**: o `jdeps` lista os módulos que a aplicação usa e o `jlink` gera um runtime só com eles (61 MB, contra 158 MB do JRE completo). Medido: `docker images` mostra **244 MB** (com o JRE padrão eram 422 MB) |
| Usuário não-root | `adduser -S fintrack` + `USER fintrack`. `docker run --rm fintrack:latest id` → `uid=100(fintrack)` |
| `HEALTHCHECK` | `wget` em `/actuator/health` a cada 10 s, com 60 s de tolerância na subida |

Outros detalhes:
- **Camadas por frequência de mudança:** dependências (64 MB, mudam pouco) numa camada e
  o código da aplicação (~100 KB) em outra. Num rebuild depois de mudar só o código, o
  Docker reaproveita a camada grande.
- **Cache do Maven entre builds:** `RUN --mount=type=cache,target=/root/.m2`.
- **`CMD` e não `ENTRYPOINT`:** assim `docker run <imagem> id` executa o `id` no lugar da
  aplicação (como pede a verificação da rubrica). Na forma de lista (`["java", ...]`), o
  Java é o processo 1 do container e recebe direto o SIGTERM do `docker stop`, o que faz
  o graceful shutdown da Etapa 8 funcionar.
- **`-XX:MaxRAMPercentage=75`:** a heap acompanha o limite de memória do container, em vez
  de a JVM calcular pela memória da máquina inteira.
- **`.dockerignore`:** `target/`, `.git/`, `.env`, `docs/` e afins ficam fora do contexto do
  build. O `.env` nunca entra numa imagem.
- **Fim de linha:** o `.gitattributes` força LF em `mvnw`, `*.sh` e `Dockerfile`, e o
  Dockerfile ainda remove `\r` do `mvnw` (um checkout no Windows pode trazer CRLF, que
  quebra scripts no Linux).

### docker-compose.yml
Dois serviços:
- **`postgres`**: o mesmo das etapas anteriores, com healthcheck `pg_isready`.
- **`api`**: `build: .` (o Dockerfile acima), `depends_on` com
  `condition: service_healthy` (a API só inicia depois que o banco **responde**, e não
  apenas quando o container dele existe), `SPRING_PROFILES_ACTIVE=prod` por padrão,
  `stop_grace_period: 30s` (maior que os 20 s do graceful shutdown) e
  `restart: unless-stopped`.

As variáveis vêm do `.env` (fora do Git); o `.env.example` versionado tem todas, com
valores de exemplo que já funcionam. Dentro da rede do compose, a API acessa o banco por
`jdbc:postgresql://postgres:5432/...` (nome do serviço e porta interna).

Mudanças em relação ao compose anterior:
- saiu o `container_name: fintrack`: com nome fixo, não dá para subir duas cópias do
  compose ao mesmo tempo (o `verificar.sh` precisa). O container do banco agora se chama
  `fintrack-postgres-1`, e o volume (`fintrack_fintrack-dados`) continua o mesmo, com os
  dados;
- as portas do lado do PC são configuráveis (`DB_PORTA`, padrão 5433; `API_PORTA`,
  padrão 8081);
- para desenvolver só com o banco: `docker compose up -d postgres`.

**Reprodutibilidade, verificada:** cópia limpa do projeto em outra pasta, só com os
arquivos versionados, `cp .env.example .env` e `docker compose up -d --build`:
os dois containers ficaram `healthy` em 1min35s (primeira vez: baixa as imagens e
compila) e `/actuator/health` respondeu `{"status":"UP"}` com o componente `banco`. O
teste usou `DB_PORTA`/`API_PORTA` alternativas só para não colidir com o banco de
desenvolvimento já em execução.

### scripts/verificar.sh
Pipeline local de qualidade, em 4 passos. Termina com código 0 só se tudo passar:
1. `./mvnw clean verify` (todos os testes + cobertura mínima);
2. `docker compose up -d --build --wait`: o `--wait` só volta quando os healthchecks do
   banco **e da API** estão `healthy`;
3. smoke test com `curl`: health `UP`, `401` sem token, registro, login, conta,
   categoria, lançamento, relatório mensal (confere `totalDespesas = 150.90`) e o CSV;
4. derruba tudo com `docker compose down -v`, num `trap ... EXIT`, então roda também
   quando um passo falha.

O compose da verificação é **isolado** do de desenvolvimento: outro nome de projeto
(`COMPOSE_PROJECT_NAME=fintrack-verificacao`, logo outros containers e outro volume) e
outras portas (55433 e 58081). O banco de desenvolvimento não é tocado, e o volume da
verificação é apagado no fim. O JSON é lido com `sed`, sem depender do `jq`.

```bash
bash scripts/verificar.sh   # Git Bash no Windows, ou terminal no Linux/macOS
```

Medido: 3min26s do começo ao fim, código de saída `0`:
```
==> 3/4 Smoke test
    ok: health UP
    ok: sem token: 401
    ok: registro
    ok: login (token recebido)
    ok: conta e categoria criadas
    ok: lançamento criado
    ok: relatório mensal: totalDespesas = 150.90
    ok: relatório em CSV
==> 4/4 Tudo certo
==> Derrubando o compose da verificação (containers e volume)
```

### CI (`.github/workflows/ci.yml`)
Roda a cada push em `main`/`master`, a cada pull request e sob demanda. Dois jobs:
1. **Build e testes:** Java 21 (Temurin) com `cache: maven` (guarda o `~/.m2` com chave
   pelo hash do `pom.xml`) e `./mvnw -B verify`. O runner `ubuntu-latest` já tem Docker,
   então os testes com Testcontainers funcionam lá. O relatório do JaCoCo fica guardado
   como artefato.
2. **Imagem Docker** (só se o 1 passar): `docker build` e confere tamanho < 300 MB e
   usuário não-root.

O repositório é só local, então a CI nunca rodou no GitHub. O YAML foi validado com o
SnakeYAML (o leitor de YAML que vem com o Spring Boot): o arquivo é válido e tem os 2
jobs com os passos esperados. Para rodar localmente, existe o
[`act`](https://github.com/nektos/act).

`concurrency` cancela uma execução antiga quando chega um push novo no mesmo branch, e
`permissions: contents: read` dá ao job só a permissão de ler o código.

### Documentação da arquitetura
O [`docs/ARQUITETURA.md`](docs/ARQUITETURA.md) tem o diagrama das camadas, o caminho de
uma requisição, o desenho da implantação, 8 decisões em formato de ADR curto (contexto,
decisão, consequências) e o que eu faria diferente.

### Desafios opcionais

#### Cache com Caffeine em `GET /api/v1/categorias`
- `spring-boot-starter-cache` + `caffeine`; a `CacheConfig` liga o `@EnableCaching`, e o
  Spring Boot monta o `CaffeineCacheManager` a partir de `spring.cache.*`:
  `maximumSize=100,expireAfterWrite=10m,recordStats`.
- `CategoriaServico.listar()` tem `@Cacheable("categorias")`: a primeira chamada vai ao
  banco, as seguintes devolvem a lista guardada. `criar`, `atualizar` e `remover` têm
  `@CacheEvict(allEntries = true)`: toda escrita esvazia o cache.
- O serviço passou a devolver `List<CategoriaResponse>` (records imutáveis) em vez de
  entidades: guardar entidades JPA num cache é perigoso, porque elas ficam desligadas da
  sessão e quem as recebe poderia alterá-las.
- Funciona porque as categorias são as mesmas para todos os usuários. As contas e os
  lançamentos, que são por usuário, não têm cache.
- O `expireAfterWrite=10m` é uma rede de segurança: se alguma escrita escapar do
  `@CacheEvict`, a lista se corrige sozinha em até 10 minutos.
- O `recordStats` alimenta as métricas `cache.gets` (com tag `result=hit/miss`) no
  `/actuator/metrics`.
- **Teste (`CategoriaCacheTest`):** o cache só existe no proxy que o Spring cria em volta
  do serviço, então o teste sobe um contexto mínimo (`ApplicationContextRunner` com o
  serviço real, a `CacheConfig` e a autoconfiguração de cache) e um repositório mock que
  conta as consultas: 3 listagens = 1 consulta; depois de `criar`, a listagem traz a
  categoria nova; `atualizar` e `remover` também esvaziam.

#### Relatório em CSV: `GET /api/v1/relatorios/mensal/csv?ano=&mes=`
O mesmo relatório (mesmas validações e mesmo filtro por usuário), como arquivo:
```
ano,mes,tipo,categoria,total
2026,10,RECEITA,Salário,5000.00
2026,10,DESPESA,Moradia,1200.00
2026,10,RECEITA,,5000.00
2026,10,DESPESA,,1350.90
```
- Padrão RFC 4180: vírgula entre colunas, ponto decimal, linhas terminadas em CRLF. As
  duas últimas linhas (categoria vazia) são os totais do mês por tipo.
- Resposta `text/csv; charset=UTF-8` com
  `Content-Disposition: attachment; filename="relatorio-2026-10.csv"`: o navegador baixa o
  arquivo.
- **Injeção de CSV:** o nome da categoria é digitado pelo usuário. Um nome como
  `=HYPERLINK(...)` seria executado como fórmula ao abrir o arquivo no Excel. O
  `RelatorioCsv` põe um apóstrofo na frente de textos que começam com `=`, `+`, `-`, `@`
  (a planilha trata como texto) e põe entre aspas os que têm vírgula, aspas ou quebra de
  linha.
- Erro (mês inválido, por exemplo) continua saindo em Problem Details, mesmo com
  `Accept: text/csv`.
- Testes: `RelatorioCsvTest` (formato exato, mês vazio e 7 casos de proteção de texto) e
  2 testes novos no `RelatorioControllerTest`.

#### Limite de tentativas no login (rate limit)
O `LimiteDeLoginFiltro` protege o `POST /api/v1/auth/login` contra força bruta:
- conta as **falhas** (respostas `401`) por IP. Depois de **5 falhas em 15 minutos**
  (`fintrack.login.max-falhas` e `fintrack.login.janela`, validados como as outras
  propriedades), o login desse IP responde **`429 Too Many Requests`** em Problem Details,
  com o cabeçalho `Retry-After` (segundos até liberar), até a janela acabar, **mesmo com a
  senha certa**;
- só falhas contam: quem acerta a senha nunca é bloqueado, e um login bem-sucedido zera a
  contagem;
- o IP é o `getRemoteAddr()`. O cabeçalho `X-Forwarded-For` é ignorado de propósito,
  porque qualquer cliente pode inventá-lo e trocar de "IP" a cada tentativa. Atrás de um
  proxy confiável, o certo seria configurar `server.forward-headers-strategy`;
- as contagens ficam num cache Caffeine (no máximo 10 mil IPs). Com mais de uma instância
  da API, cada uma contaria separado; aí elas iriam para um armazenamento compartilhado
  (Redis);
- o bloqueio vai para o log em `WARN`, **sem o IP** (endereço IP é dado pessoal).

Testes: `LimiteDeLoginFiltroTest` (unitário, com um relógio que o teste avança: bloqueia
na 4ª tentativa com limite 3, libera quando a janela acaba, sucesso zera, um IP não afeta
outro, sucessos nunca bloqueiam, outras rotas não são filtradas) e, no
`LancamentoIntegracaoTest`, 5 senhas erradas seguidas de uma certa → `429` com
`Retry-After`.

#### Build nativo com GraalVM
O `Dockerfile.native` compila a API para um executável nativo (sem JVM) com GraalVM:
```bash
docker build -f Dockerfile.native -t fintrack:nativo .
```
- O `pom.xml` ganhou o `native-maven-plugin` (versão gerenciada pelo Spring Boot). O
  profile `native` do Spring Boot liga o processamento AOT, que gera, no build, o código
  de configuração que normalmente seria descoberto por reflexão na hora de subir.
- O build nativo é pesado: de **5 a 9 minutos** e cerca de **7,5 GB de RAM** no pico. Por
  isso ele fica fora do CI e do `verificar.sh`: o build normal (JVM) continua sendo o
  oficial.

Números medidos (mesma máquina, perfil `prod`, banco já de pé):

| | JVM (`Dockerfile`) | Nativo (`Dockerfile.native`) |
|---|---|---|
| Subida (`Started FintrackApplication in`) | 7,7 a 8,7 s | **0,87 a 1,06 s** |
| Memória em uso (`docker stats`) | 323 a 357 MiB | **113 a 121 MiB** |
| Imagem (`docker images`) | **244 MB** | 387 MB |
| Tempo de build | ~1,5 min | 5 a 9 min |

A imagem nativa ficou maior porque roda sobre `debian:bookworm-slim` (o executável precisa
da glibc) e o executável carrega tudo dentro dele; a da JVM usa Alpine com um JRE recortado
pelo `jlink`.

**O que precisou de ajuste.** No nativo, só existe em tempo de execução o que o compilador
consegue ver no build. Tudo o que o Java faz por reflexão (criar objeto pelo nome da classe,
ler campo pelo nome) precisa ser declarado antes, como "dica" (*hint*). Cada problema abaixo
apareceu só rodando a versão nativa; os testes na JVM passavam:

1. **Configuração tipada:** a aplicação nem subia, com `MissingReflectionRegistrationError`
   no campo `tamanhoMaximo` de `FintrackPropriedades.Paginacao`. O Hibernate Validator lê
   os campos dos records internos por reflexão para validar. Correção:
   `@RegisterReflectionForBinding` com os quatro records em `FintrackPropriedades`.
2. **Arrays de parâmetros do Hibernate:** `Cannot reflectively instantiate the array class
   'java.util.UUID[]'` ao montar o `entityManagerFactory`. Correção: a `NativoConfig`
   registra os tipos de array usados nas consultas (`UUID[]`, `BigDecimal[]`,
   `LocalDate[]`...).
3. **Validador próprio:** toda requisição com valor em dinheiro dava 500, com
   `NoSuchMethodException: ValorMonetarioValidator.<init>()`. O Bean Validation cria o
   validador do `@ValorMonetario` pelo construtor, via reflexão. Correção: dica de
   construtor na `NativoConfig`.
4. **Erros de validação:** um corpo inválido devolvia o erro padrão do Spring em vez do
   Problem Details, com `Failure in @ExceptionHandler TratadorDeErros#handleException` no
   log. O Jackson não conseguia serializar o record `ErroDeCampo` (a lista `erros`).
   Correção: `@RegisterReflectionForBinding(TratadorDeErros.ErroDeCampo.class)` na
   `NativoConfig`.
5. **Proxies LAZY do Hibernate:** criar conta ou lançamento dava 500 com
   `HibernateException: Generation of HibernateProxy instances at runtime is not allowed
   when the configured BytecodeProvider is 'none'`. Os relacionamentos
   `@ManyToOne(fetch = LAZY)` usam classes "proxy" que o Hibernate gera enquanto o programa
   roda, e o nativo não permite gerar classes nessa hora. Correção: o
   `hibernate-maven-plugin` (goal `enhance`, com `enableLazyInitialization`) no profile
   `native` do `pom.xml`. Ele modifica as entidades **no build**, que passam a carregar o
   comportamento lazy dentro delas mesmas. Fica só no profile `native`, então o build
   normal e os testes não mudam.

**Resultado:** com os cinco ajustes, o fluxo inteiro funciona na versão nativa, sem nenhuma
linha `ERROR` no log. Testado à mão contra o banco de desenvolvimento: health, registro,
login, `401` sem token, criar conta, categoria e lançamento, buscar, listar com filtro e
ordenação, `PUT`, saldo calculado, relatório e CSV, `400` com a lista de campos, `400` para
3 casas decimais, `409` ao excluir conta em uso, métrica `fintrack.lancamentos.criados`,
`429` do limite de login e desligamento gracioso.

**Limite conhecido:** os testes automáticos (`./mvnw verify`) rodam na JVM. Rodar a suíte
como nativa (`-PnativeTest`) não foi feito, porque cada build leva vários minutos e quase
toda a RAM da máquina. Um problema de reflexão novo só aparece rodando a imagem nativa.

### Testes da etapa
Total: 199 testes (eram 175); cobertura de 100% das linhas nos seis serviços.
