package com.example.fintrack.categoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import com.example.fintrack.UsuarioLogadoNosTestesWeb;

@WebMvcTest(CategoriaController.class)
@Import(UsuarioLogadoNosTestesWeb.class)
class CategoriaControllerTest {

    private static final String URL = "/api/v1/categorias";
    private static final String PROBLEM_JSON = "application/problem+json";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CategoriaServico servico;

    /** O id é gerado pelo banco, então nos testes ele é definido por reflexão. */
    private static Categoria categoria(UUID id, String nome, String cor) {
        Categoria categoria = new Categoria(nome, cor);
        ReflectionTestUtils.setField(categoria, "id", id);
        return categoria;
    }

    private static String corpo(String nome, String cor) {
        return """
                { "nome": "%s", "cor": "%s" }
                """.formatted(nome, cor);
    }

    @Test
    void deveCriarCategoriaERetornar201ComLocation() throws Exception {
        UUID id = UUID.randomUUID();
        when(servico.criar("Mercado", "#FF8800")).thenReturn(categoria(id, "Mercado", "#FF8800"));

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("Mercado", "#FF8800")))
                .andExpect(status().isCreated())
                .andExpect(result -> assertThat(result.getResponse().getHeader("Location"))
                        .endsWith(URL + "/" + id))
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.nome").value("Mercado"))
                .andExpect(jsonPath("$.cor").value("#FF8800"));
    }

    @Test
    void deveRetornar400ComNomeECorQuandoOCorpoEstaVazio() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.erros.length()").value(2))
                .andExpect(jsonPath("$.erros[?(@.campo == 'nome')]").exists())
                .andExpect(jsonPath("$.erros[?(@.campo == 'cor')]").exists());

        verifyNoInteractions(servico);
    }

    @Test
    void deveRetornar400ApenasNaCorQuandoOFormatoEInvalido() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("Mercado", "vermelho")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.length()").value(1))
                .andExpect(jsonPath("$.erros[0].campo").value("cor"));

        verifyNoInteractions(servico);
    }

    @Test
    void deveRetornar400ApenasNoNomeQuandoPassaDe60Caracteres() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("A".repeat(61), "#FF8800")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.length()").value(1))
                .andExpect(jsonPath("$.erros[0].campo").value("nome"));

        verifyNoInteractions(servico);
    }

    @Test
    void deveListarCategorias() throws Exception {
        when(servico.listar()).thenReturn(List.of(
                new CategoriaResponse(UUID.randomUUID(), "Alimentação", "#FF8800"),
                new CategoriaResponse(UUID.randomUUID(), "Moradia", "#3366CC")));

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].nome").value("Alimentação"))
                .andExpect(jsonPath("$[1].nome").value("Moradia"));
    }

    @Test
    void deveRetornar404NoFormatoPadraoQuandoACategoriaNaoExiste() throws Exception {
        UUID id = UUID.randomUUID();
        when(servico.buscar(id)).thenThrow(new CategoriaNaoEncontradaException(id));

        mockMvc.perform(get(URL + "/" + id))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Categoria não encontrada"));
    }

    @Test
    void deveAtualizarERetornar200() throws Exception {
        UUID id = UUID.randomUUID();
        when(servico.atualizar(id, "Supermercado", "#00AA55"))
                .thenReturn(categoria(id, "Supermercado", "#00AA55"));

        mockMvc.perform(put(URL + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("Supermercado", "#00AA55")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Supermercado"))
                .andExpect(jsonPath("$.cor").value("#00AA55"));
    }

    @Test
    void deveRemoverERetornar204SemCorpo() throws Exception {
        UUID id = UUID.randomUUID();

        mockMvc.perform(delete(URL + "/" + id))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(servico).remover(id);
    }

    @Test
    void deveRetornar409SemVazarDetalhesQuandoACategoriaEstaEmUso() throws Exception {
        UUID id = UUID.randomUUID();
        doThrow(new DataIntegrityViolationException("viola fk_lancamento_categoria"))
                .when(servico).remover(id);

        mockMvc.perform(delete(URL + "/" + id))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Conflito de integridade"))
                .andExpect(result -> assertThat(result.getResponse().getContentAsString())
                        .doesNotContain("fk_lancamento_categoria"));
    }

    @Test
    void deveRetornar404AoRemoverCategoriaInexistente() throws Exception {
        UUID id = UUID.randomUUID();
        doThrow(new CategoriaNaoEncontradaException(id)).when(servico).remover(id);

        mockMvc.perform(delete(URL + "/" + id))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON));
    }
}