package com.example.fintrack.observabilidade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.example.fintrack.TestcontainersConfig;
import com.jayway.jsonpath.JsonPath;

/**
 * Actuator, métrica e requestId com a aplicação inteira e PostgreSQL real.
 * As rotas do Actuator não existem num @WebMvcTest, por isso o teste é de integração.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class ObservabilidadeIntegracaoTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthDeveSerPublicoEMostrarOIndicadorDoBanco() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components.banco.status").value("UP"))
                // sem token, nada de detalhes internos
                .andExpect(jsonPath("$.components.banco.details").doesNotExist());
    }

    @Test
    void healthComTokenDeveMostrarAVersaoDoSchema() throws Exception {
        mockMvc.perform(get("/actuator/health").with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.banco.details.versaoDoSchema").value("7"));
    }

    @Test
    void infoDeveSerPublico() throws Exception {
        mockMvc.perform(get("/actuator/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.java.version").exists());
    }

    @Test
    void metricsDeveExigirToken() throws Exception {
        mockMvc.perform(get("/actuator/metrics")).andExpect(status().isUnauthorized());

        mockMvc.perform(get("/actuator/metrics").with(jwt())).andExpect(status().isOk());
    }

    @Test
    void contadorDeLancamentosCriadosDeveAumentarDepoisDoPost() throws Exception {
        String token = registrarELogar();
        String contaId = postarERetornarId(token, "/api/v1/contas", """
                { "nome": "Conta métrica", "saldoInicial": 100.00 }
                """);
        String categoriaId = postarERetornarId(token, "/api/v1/categorias", """
                { "nome": "Categoria métrica %s", "cor": "#FF8800" }
                """.formatted(UUID.randomUUID()));
        double antes = contagemDeDespesasCriadas();

        postarERetornarId(token, "/api/v1/lancamentos", """
                { "descricao": "Café", "valor": 7.50, "data": "2026-10-01", "tipo": "DESPESA",
                  "contaId": "%s", "categoriaId": "%s" }
                """.formatted(contaId, categoriaId));

        assertThat(contagemDeDespesasCriadas()).isEqualTo(antes + 1);
    }

    @Test
    void todaRespostaDeveTerORequestId() throws Exception {
        mockMvc.perform(get("/api/v1/contas"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("X-Request-Id", matchesPattern("[0-9a-f-]{36}")));
    }

    // ---------- apoio ----------

    /** Lê o contador pelo próprio Actuator; antes do primeiro lançamento ele ainda não existe. */
    private double contagemDeDespesasCriadas() throws Exception {
        var resultado = mockMvc.perform(get("/actuator/metrics/fintrack.lancamentos.criados")
                        .param("tag", "tipo:DESPESA")
                        .with(jwt()))
                .andReturn().getResponse();
        if (resultado.getStatus() == 404) {
            return 0;
        }
        Number valor = JsonPath.read(resultado.getContentAsString(), "$.measurements[0].value");
        return valor.doubleValue();
    }

    private String registrarELogar() throws Exception {
        String credenciais = """
                { "email": "metrica-%s@teste.com", "senha": "senha-de-teste-123" }
                """.formatted(UUID.randomUUID());
        mockMvc.perform(post("/api/v1/auth/registro").contentType(MediaType.APPLICATION_JSON).content(credenciais))
                .andExpect(status().isCreated());
        String resposta = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(credenciais))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(resposta, "$.token");
    }

    private String postarERetornarId(String token, String url, String json) throws Exception {
        String resposta = mockMvc.perform(post(url)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(resposta, "$.id");
    }
}
