package com.example.fintrack.lancamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.jayway.jsonpath.JsonPath;

/**
 * Teste de ponta a ponta: aplicação inteira + PostgreSQL real em container + login de verdade.
 * Cada teste registra usuários com e-mail único e cria os próprios dados, então não depende
 * dos dados de exemplo nem da ordem de execução.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class LancamentoIntegracaoTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void semTokenDeveRetornar401() throws Exception {
        mockMvc.perform(get("/api/v1/contas")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/lancamentos")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/relatorios/mensal").param("ano", "2026").param("mes", "10"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void deveCriarBuscarFiltrarEExcluirLancamento() throws Exception {
        String token = registrarELogar("fluxo");
        String contaId = criarConta(token, "Conta integração");
        String categoriaId = criarCategoria(token, "Mercado integração");

        // criar
        String idDespesa = criarLancamento(token, "Feira", "150.90", "2026-10-01", "DESPESA", contaId, categoriaId);
        criarLancamento(token, "Reembolso", "40.00", "2026-10-02", "RECEITA", contaId, categoriaId);

        // buscar
        mockMvc.perform(comToken(get("/api/v1/lancamentos/{id}", idDespesa), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.descricao").value("Feira"))
                .andExpect(jsonPath("$.valor").value(150.90))
                .andExpect(jsonPath("$.contaNome").value("Conta integração"))
                .andExpect(jsonPath("$.categoriaNome").value("Mercado integração"));

        // filtrar: só a despesa da conta criada neste teste
        mockMvc.perform(comToken(get("/api/v1/lancamentos"), token)
                        .param("contaId", contaId)
                        .param("tipo", "DESPESA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.conteudo[0].id").value(idDespesa));

        // saldo calculado no banco: 1000.00 - 150.90 + 40.00
        mockMvc.perform(comToken(get("/api/v1/contas/{id}", contaId), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saldoAtual").value(889.10));

        // excluir
        mockMvc.perform(comToken(delete("/api/v1/lancamentos/{id}", idDespesa), token))
                .andExpect(status().isNoContent());

        mockMvc.perform(comToken(get("/api/v1/lancamentos/{id}", idDespesa), token))
                .andExpect(status().isNotFound());

        mockMvc.perform(comToken(get("/api/v1/lancamentos"), token).param("contaId", contaId))
                .andExpect(jsonPath("$.totalElementos").value(1));
    }

    @Test
    void deveRetornar409AoExcluirContaComLancamentos() throws Exception {
        String token = registrarELogar("conflito");
        String contaId = criarConta(token, "Conta em uso");
        String categoriaId = criarCategoria(token, "Categoria em uso");
        criarLancamento(token, "Aluguel", "1200.00", "2026-10-10", "DESPESA", contaId, categoriaId);

        mockMvc.perform(comToken(delete("/api/v1/contas/{id}", contaId), token))
                .andExpect(status().isConflict())
                .andExpect(header().string("Content-Type", "application/problem+json"));

        mockMvc.perform(comToken(get("/api/v1/contas/{id}", contaId), token))
                .andExpect(status().isOk());
    }

    @Test
    void usuarioNaoDeveVerNemAlterarDadosDeOutroUsuario() throws Exception {
        String tokenA = registrarELogar("ana");
        String tokenB = registrarELogar("bruno");
        String contaDaAna = criarConta(tokenA, "Conta da Ana");
        String categoria = criarCategoria(tokenA, "Categoria compartilhada");
        String lancamentoDaAna = criarLancamento(tokenA, "Mercado da Ana", "100.00", "2026-10-05",
                "DESPESA", contaDaAna, categoria);

        // B não enxerga a conta nem o lançamento de A: 404, como se não existissem
        mockMvc.perform(comToken(get("/api/v1/contas/{id}", contaDaAna), tokenB))
                .andExpect(status().isNotFound());
        mockMvc.perform(comToken(get("/api/v1/lancamentos/{id}", lancamentoDaAna), tokenB))
                .andExpect(status().isNotFound());

        // B não altera nem exclui
        mockMvc.perform(comToken(put("/api/v1/contas/{id}", contaDaAna), tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"nome\": \"Roubada\", \"saldoInicial\": 0 }"))
                .andExpect(status().isNotFound());
        mockMvc.perform(comToken(delete("/api/v1/lancamentos/{id}", lancamentoDaAna), tokenB))
                .andExpect(status().isNotFound());

        // B não lança na conta de A
        mockMvc.perform(comToken(post("/api/v1/lancamentos"), tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpoLancamento("Intruso", "1.00", "2026-10-05", "DESPESA", contaDaAna, categoria)))
                .andExpect(status().isNotFound());

        // listas e relatório de B não trazem nada de A
        mockMvc.perform(comToken(get("/api/v1/contas"), tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(comToken(get("/api/v1/lancamentos"), tokenB).param("contaId", contaDaAna))
                .andExpect(jsonPath("$.totalElementos").value(0));
        mockMvc.perform(comToken(get("/api/v1/relatorios/mensal"), tokenB).param("ano", "2026").param("mes", "10"))
                .andExpect(jsonPath("$.totalDespesas").value(0));

        // e os dados de A continuam intactos
        mockMvc.perform(comToken(get("/api/v1/contas/{id}", contaDaAna), tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Conta da Ana"));
        mockMvc.perform(comToken(get("/api/v1/lancamentos/{id}", lancamentoDaAna), tokenA))
                .andExpect(status().isOk());
    }

    @Test
    void loginDeveSerBloqueadoDepoisDeCincoSenhasErradasDoMesmoIp() throws Exception {
        String email = "forca-bruta-" + UUID.randomUUID() + "@teste.com";
        mockMvc.perform(post("/api/v1/auth/registro").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "email": "%s", "senha": "senha-certa-123" }
                                """.formatted(email)))
                .andExpect(status().isCreated());
        String senhaErrada = """
                { "email": "%s", "senha": "senha-errada-123" }
                """.formatted(email);

        // IP próprio deste teste, para o bloqueio não atingir os logins dos outros testes
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/login").with(doIp("192.0.2.50"))
                            .contentType(MediaType.APPLICATION_JSON).content(senhaErrada))
                    .andExpect(status().isUnauthorized());
        }

        // a sexta tentativa é recusada antes de conferir a senha, mesmo estando certa
        mockMvc.perform(post("/api/v1/auth/login").with(doIp("192.0.2.50"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "email": "%s", "senha": "senha-certa-123" }
                                """.formatted(email)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.status").value(429));
    }

    // ---------- apoio ----------

    private static RequestPostProcessor doIp(String ip) {
        return requisicao -> {
            requisicao.setRemoteAddr(ip);
            return requisicao;
        };
    }

    /** Registra um usuário com e-mail único e devolve o token do login, como um cliente real faria. */
    private String registrarELogar(String apelido) throws Exception {
        String email = apelido + "-" + UUID.randomUUID() + "@teste.com";
        String credenciais = """
                { "email": "%s", "senha": "senha-de-teste-123" }
                """.formatted(email);

        mockMvc.perform(post("/api/v1/auth/registro")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(credenciais))
                .andExpect(status().isCreated());

        String resposta = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(credenciais))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(resposta, "$.token");
    }

    private static MockHttpServletRequestBuilder comToken(MockHttpServletRequestBuilder requisicao, String token) {
        return requisicao.header("Authorization", "Bearer " + token);
    }

    private String criarConta(String token, String nome) throws Exception {
        return postarERetornarId(token, "/api/v1/contas", """
                { "nome": "%s", "saldoInicial": 1000.00 }
                """.formatted(nome));
    }

    private String criarCategoria(String token, String nome) throws Exception {
        return postarERetornarId(token, "/api/v1/categorias", """
                { "nome": "%s", "cor": "#FF8800" }
                """.formatted(nome));
    }

    private String criarLancamento(String token, String descricao, String valor, String data, String tipo,
                                   String contaId, String categoriaId) throws Exception {
        return postarERetornarId(token, "/api/v1/lancamentos",
                corpoLancamento(descricao, valor, data, tipo, contaId, categoriaId));
    }

    private static String corpoLancamento(String descricao, String valor, String data, String tipo,
                                          String contaId, String categoriaId) {
        return """
                {
                  "descricao": "%s",
                  "valor": %s,
                  "data": "%s",
                  "tipo": "%s",
                  "contaId": "%s",
                  "categoriaId": "%s"
                }
                """.formatted(descricao, valor, data, tipo, contaId, categoriaId);
    }

    private String postarERetornarId(String token, String url, String json) throws Exception {
        String resposta = mockMvc.perform(comToken(post(url), token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(resposta, "$.id");
        assertThat(id).isNotBlank();
        return id;
    }
}
