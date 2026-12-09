package com.example.fintrack.lancamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.jayway.jsonpath.JsonPath;

/**
 * Teste de ponta a ponta: aplicação inteira + PostgreSQL real em container.
 * Cada teste cria a própria conta e categoria e filtra por elas, então não depende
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
    void deveCriarBuscarFiltrarEExcluirLancamento() throws Exception {
        String contaId = criarConta("Conta integração");
        String categoriaId = criarCategoria("Mercado integração");

        // criar
        String idDespesa = criarLancamento("Feira", "150.90", "2026-10-01", "DESPESA", contaId, categoriaId);
        criarLancamento("Reembolso", "40.00", "2026-10-02", "RECEITA", contaId, categoriaId);

        // buscar
        mockMvc.perform(get("/api/v1/lancamentos/{id}", idDespesa))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.descricao").value("Feira"))
                .andExpect(jsonPath("$.valor").value(150.90))
                .andExpect(jsonPath("$.contaNome").value("Conta integração"))
                .andExpect(jsonPath("$.categoriaNome").value("Mercado integração"));

        // filtrar: só a despesa da conta criada neste teste
        mockMvc.perform(get("/api/v1/lancamentos")
                        .param("contaId", contaId)
                        .param("tipo", "DESPESA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.conteudo[0].id").value(idDespesa));

        // saldo calculado no banco: 1000.00 - 150.90 + 40.00
        mockMvc.perform(get("/api/v1/contas/{id}", contaId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saldoAtual").value(889.10));

        // excluir
        mockMvc.perform(delete("/api/v1/lancamentos/{id}", idDespesa))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/lancamentos/{id}", idDespesa))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/lancamentos").param("contaId", contaId))
                .andExpect(jsonPath("$.totalElementos").value(1));
    }

    @Test
    void deveRetornar409AoExcluirContaComLancamentos() throws Exception {
        String contaId = criarConta("Conta em uso");
        String categoriaId = criarCategoria("Categoria em uso");
        criarLancamento("Aluguel", "1200.00", "2026-10-10", "DESPESA", contaId, categoriaId);

        mockMvc.perform(delete("/api/v1/contas/{id}", contaId))
                .andExpect(status().isConflict())
                .andExpect(header().string("Content-Type", "application/problem+json"));

        mockMvc.perform(get("/api/v1/contas/{id}", contaId))
                .andExpect(status().isOk());
    }

    // ---------- apoio ----------

    private String criarConta(String nome) throws Exception {
        return postarERetornarId("/api/v1/contas", """
                { "nome": "%s", "saldoInicial": 1000.00 }
                """.formatted(nome));
    }

    private String criarCategoria(String nome) throws Exception {
        return postarERetornarId("/api/v1/categorias", """
                { "nome": "%s", "cor": "#FF8800" }
                """.formatted(nome));
    }

    private String criarLancamento(String descricao, String valor, String data, String tipo,
                                   String contaId, String categoriaId) throws Exception {
        return postarERetornarId("/api/v1/lancamentos", """
                {
                  "descricao": "%s",
                  "valor": %s,
                  "data": "%s",
                  "tipo": "%s",
                  "contaId": "%s",
                  "categoriaId": "%s"
                }
                """.formatted(descricao, valor, data, tipo, contaId, categoriaId));
    }

    private String postarERetornarId(String url, String json) throws Exception {
        String resposta = mockMvc.perform(post(url)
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
