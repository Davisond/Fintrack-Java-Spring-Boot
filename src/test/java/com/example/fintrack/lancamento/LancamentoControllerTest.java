package com.example.fintrack.lancamento;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.fintrack.UsuarioLogadoNosTestesWeb;
import com.example.fintrack.comum.PaginaResponse;
import com.example.fintrack.conta.ContaNaoEncontradaException;

@WebMvcTest(LancamentoController.class)
@Import(UsuarioLogadoNosTestesWeb.class)
class LancamentoControllerTest {

    private static final String URL = "/api/v1/lancamentos";
    private static final UUID CONTA_ID = UUID.fromString("00000000-0000-0000-0000-0000000000c1");
    private static final UUID CATEGORIA_ID = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final String PROBLEM_JSON = "application/problem+json";
    private static final UUID USUARIO = UsuarioLogadoNosTestesWeb.ID;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private LancamentoServico servico;

    // ---------- apoio ----------

    private static String corpo(String valor, String data, String tipo) {
        return """
                {
                  "descricao": "Mercado",
                  "valor": %s,
                  "data": "%s",
                  "tipo": "%s",
                  "contaId": "%s",
                  "categoriaId": "%s"
                }
                """.formatted(valor, data, tipo, CONTA_ID, CATEGORIA_ID);
    }

    private static LancamentoResponse resposta(UUID id) {
        return new LancamentoResponse(id, "Mercado", new BigDecimal("150.90"),
                LocalDate.of(2026, 10, 1), TipoLancamento.DESPESA,
                CONTA_ID, "Corrente", CATEGORIA_ID, "Mercado");
    }

    private static PaginaResponse<LancamentoResponse> paginaCom(LancamentoResponse... itens) {
        return new PaginaResponse<>(List.of(itens), 0, 20, itens.length, 1);
    }

    // ---------- criação ----------

    @Test
    void deveCriarLancamentoERetornar201ComLocation() throws Exception {
        UUID id = UUID.randomUUID();
        when(servico.criar(eq(USUARIO), any(), any(), any(), any(), any(), any())).thenReturn(resposta(id));

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("150.90", "2026-10-01", "DESPESA")))
                .andExpect(status().isCreated())
                .andExpect(result -> assertThat(result.getResponse().getHeader("Location"))
                        .endsWith(URL + "/" + id))
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.descricao").value("Mercado"))
                .andExpect(jsonPath("$.valor").value(150.90))
                .andExpect(jsonPath("$.data").value("2026-10-01"))
                .andExpect(jsonPath("$.contaNome").value("Corrente"))
                .andExpect(jsonPath("$.categoriaNome").value("Mercado"));

        ArgumentCaptor<BigDecimal> valor = ArgumentCaptor.forClass(BigDecimal.class);
        verify(servico).criar(eq(USUARIO), eq("Mercado"), valor.capture(), eq(LocalDate.of(2026, 10, 1)),
                eq(TipoLancamento.DESPESA), eq(CONTA_ID), eq(CATEGORIA_ID));
        assertThat(valor.getValue()).isEqualByComparingTo("150.90");
    }

    @Test
    void deveRetornar400ComTodosOsCamposInvalidosQuandoOCorpoEstaVazio() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Requisição inválida"))
                .andExpect(jsonPath("$.erros.length()").value(6))
                .andExpect(jsonPath("$.erros[?(@.campo == 'descricao')]").exists())
                .andExpect(jsonPath("$.erros[?(@.campo == 'valor')]").exists())
                .andExpect(jsonPath("$.erros[?(@.campo == 'data')]").exists())
                .andExpect(jsonPath("$.erros[?(@.campo == 'tipo')]").exists())
                .andExpect(jsonPath("$.erros[?(@.campo == 'contaId')]").exists())
                .andExpect(jsonPath("$.erros[?(@.campo == 'categoriaId')]").exists());

        verifyNoInteractions(servico);
    }

    @Test
    void deveRetornar400ApenasNoValorQuandoTemTresCasasDecimais() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("10.999", "2026-10-01", "DESPESA")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.length()").value(1))
                .andExpect(jsonPath("$.erros[0].campo").value("valor"));

        verifyNoInteractions(servico);
    }

    @Test
    void deveRetornar400ApenasNaDataQuandoEstaNoFuturo() throws Exception {
        String amanha = LocalDate.now().plusDays(1).toString();

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("10.00", amanha, "DESPESA")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.length()").value(1))
                .andExpect(jsonPath("$.erros[0].campo").value("data"));

        verifyNoInteractions(servico);
    }

    @Test
    void deveRetornar400NoFormatoPadraoQuandoOTipoNaoExiste() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("10.00", "2026-10-01", "XYZ")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON));

        verifyNoInteractions(servico);
    }

    @Test
    void deveRetornar404QuandoAContaInformadaNaoExiste() throws Exception {
        when(servico.criar(eq(USUARIO), any(), any(), any(), any(), any(), any()))
                .thenThrow(new ContaNaoEncontradaException(CONTA_ID));

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("10.00", "2026-10-01", "DESPESA")))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Conta não encontrada"));
    }

    // ---------- consulta por id ----------

    @Test
    void deveRetornar404NoFormatoPadraoQuandoOLancamentoNaoExiste() throws Exception {
        UUID id = UUID.randomUUID();
        when(servico.detalhar(USUARIO, id)).thenThrow(new LancamentoNaoEncontradoException(id));

        mockMvc.perform(get(URL + "/" + id))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Lançamento não encontrado"));
    }

    @Test
    void deveRetornar400QuandoOIdNaoEUmUuid() throws Exception {
        mockMvc.perform(get(URL + "/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON));

        verifyNoInteractions(servico);
    }

    @Test
    void deveRetornar500GenericoSemVazarDetalhesInternos() throws Exception {
        UUID id = UUID.randomUUID();
        when(servico.detalhar(USUARIO, id)).thenThrow(new IllegalStateException("senha-do-banco"));

        mockMvc.perform(get(URL + "/" + id))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Erro interno"))
                .andExpect(result -> assertThat(result.getResponse().getContentAsString())
                        .doesNotContain("senha-do-banco"));
    }

    // ---------- listagem, filtros e paginação ----------

    @Test
    void deveListarComPaginaPadraoOrdenadaPorDataDecrescente() throws Exception {
        UUID id = UUID.randomUUID();
        when(servico.pesquisar(eq(USUARIO), any(), any())).thenReturn(paginaCom(resposta(id)));

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conteudo.length()").value(1))
                .andExpect(jsonPath("$.conteudo[0].contaNome").value("Corrente"))
                .andExpect(jsonPath("$.totalElementos").value(1));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(servico).pesquisar(eq(USUARIO), any(), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(20);
        assertThat(pageable.getValue().getSort().getOrderFor("data").getDirection())
                .isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void devePassarOsFiltrosEAPaginacaoParaOServico() throws Exception {
        when(servico.pesquisar(eq(USUARIO), any(), any())).thenReturn(paginaCom());

        mockMvc.perform(get(URL)
                        .param("contaId", CONTA_ID.toString())
                        .param("tipo", "DESPESA")
                        .param("de", "2026-10-01")
                        .param("ate", "2026-10-31")
                        .param("page", "1")
                        .param("size", "5")
                        .param("sort", "valor,desc"))
                .andExpect(status().isOk());

        ArgumentCaptor<FiltroLancamento> filtro = ArgumentCaptor.forClass(FiltroLancamento.class);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(servico).pesquisar(eq(USUARIO), filtro.capture(), pageable.capture());

        assertThat(filtro.getValue()).isEqualTo(new FiltroLancamento(
                CONTA_ID, null, TipoLancamento.DESPESA,
                LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)));
        assertThat(pageable.getValue().getPageNumber()).isEqualTo(1);
        assertThat(pageable.getValue().getPageSize()).isEqualTo(5);
        assertThat(pageable.getValue().getSort().getOrderFor("valor").getDirection())
                .isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void deveLimitarOTamanhoDaPaginaA100() throws Exception {
        when(servico.pesquisar(eq(USUARIO), any(), any())).thenReturn(paginaCom());

        mockMvc.perform(get(URL).param("size", "1000")).andExpect(status().isOk());

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(servico).pesquisar(eq(USUARIO), any(), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(100);
    }

    @Test
    void deveRetornar400QuandoADataDoFiltroEInvalida() throws Exception {
        mockMvc.perform(get(URL).param("de", "ontem"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON));

        verifyNoInteractions(servico);
    }

    // ---------- atualização e remoção ----------

    @Test
    void deveAtualizarERetornar200() throws Exception {
        UUID id = UUID.randomUUID();
        when(servico.atualizar(eq(USUARIO), any(), any(), any(), any(), any(), any(), any())).thenReturn(resposta(id));

        mockMvc.perform(put(URL + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("99.90", "2026-10-02", "RECEITA")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()));

        verify(servico).atualizar(eq(USUARIO), eq(id), eq("Mercado"), any(), eq(LocalDate.of(2026, 10, 2)),
                eq(TipoLancamento.RECEITA), eq(CONTA_ID), eq(CATEGORIA_ID));
    }

    @Test
    void deveRemoverERetornar204SemCorpo() throws Exception {
        UUID id = UUID.randomUUID();

        mockMvc.perform(delete(URL + "/" + id))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(servico).remover(USUARIO, id);
    }

    @Test
    void deveRetornar404AoRemoverLancamentoInexistente() throws Exception {
        UUID id = UUID.randomUUID();
        doThrow(new LancamentoNaoEncontradoException(id)).when(servico).remover(USUARIO, id);

        mockMvc.perform(delete(URL + "/" + id))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON));
    }
}