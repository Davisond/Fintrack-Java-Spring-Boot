# FinTrack

API de finanças pessoais em Java 21 + Spring Boot 3.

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
