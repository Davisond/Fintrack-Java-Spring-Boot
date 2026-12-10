package com.example.fintrack.conta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import com.example.fintrack.UsuarioLogadoNosTestesWeb;

@WebMvcTest(ContaController.class)
@Import(UsuarioLogadoNosTestesWeb.class)
class ContaControllerTest {

    private static final String URL = "/api/v1/contas";
    private static final String PROBLEM_JSON = "application/problem+json";
    private static final UUID USUARIO = UsuarioLogadoNosTestesWeb.ID;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ContaServico servico;

    private static ContaResponse conta(UUID id, String nome, String inicial, String atual) {
        return new ContaResponse(id, nome, new BigDecimal(inicial), new BigDecimal(atual));
    }

    private static String corpo(String nome, String saldoInicial) {
        return """
                { "nome": "%s", "saldoInicial": %s }
                """.formatted(nome, saldoInicial);
    }

    @Test
    void deveCriarContaERetornar201ComSaldoAtualIgualAoInicial() throws Exception {
        UUID id = UUID.randomUUID();
        when(servico.criar(eq(USUARIO), eq("Corrente"), any(BigDecimal.class)))
                .thenReturn(conta(id, "Corrente", "1000.00", "1000.00"));

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("Corrente", "1000.00")))
                .andExpect(status().isCreated())
                .andExpect(result -> assertThat(result.getResponse().getHeader("Location"))
                        .endsWith(URL + "/" + id))
                .andExpect(jsonPath("$.saldoInicial").value(1000.00))
                .andExpect(jsonPath("$.saldoAtual").value(1000.00));
    }

    @Test
    void deveAceitarSaldoInicialNegativo() throws Exception {
        when(servico.criar(eq(USUARIO), eq("Cheque especial"), any(BigDecimal.class)))
                .thenReturn(conta(UUID.randomUUID(), "Cheque especial", "-250.00", "-250.00"));

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("Cheque especial", "-250.00")))
                .andExpect(status().isCreated());
    }

    @Test
    void deveRetornar400ComNomeESaldoInicialQuandoOCorpoEstaVazio() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.erros.length()").value(2))
                .andExpect(jsonPath("$.erros[?(@.campo == 'nome')]").exists())
                .andExpect(jsonPath("$.erros[?(@.campo == 'saldoInicial')]").exists());

        verifyNoInteractions(servico);
    }

    @Test
    void deveRetornar400ApenasNoSaldoInicialQuandoTemTresCasasDecimais() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("Corrente", "10.999")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.length()").value(1))
                .andExpect(jsonPath("$.erros[0].campo").value("saldoInicial"));

        verifyNoInteractions(servico);
    }

    @Test
    void deveListarContasComSaldoAtual() throws Exception {
        when(servico.listarComSaldo(USUARIO)).thenReturn(List.of(
                conta(UUID.randomUUID(), "Corrente", "1000.00", "1349.10"),
                conta(UUID.randomUUID(), "Poupança", "200.00", "200.00")));

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].saldoAtual").value(1349.10))
                .andExpect(jsonPath("$[1].saldoAtual").value(200.00));
    }

    @Test
    void deveRetornar404NoFormatoPadraoQuandoAContaNaoExiste() throws Exception {
        UUID id = UUID.randomUUID();
        when(servico.detalhar(USUARIO, id)).thenThrow(new ContaNaoEncontradaException(id));

        mockMvc.perform(get(URL + "/" + id))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Conta não encontrada"));
    }

    @Test
    void naoDevePermitirEditarOSaldoAtualPelaApi() throws Exception {
        UUID id = UUID.randomUUID();
        when(servico.atualizar(eq(USUARIO), eq(id), eq("Corrente"), any(BigDecimal.class)))
                .thenReturn(conta(id, "Corrente", "200.00", "220.00"));

        mockMvc.perform(put(URL + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "nome": "Corrente", "saldoInicial": 200.00, "saldoAtual": 999999.00 }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saldoAtual").value(220.00));

        ArgumentCaptor<BigDecimal> saldoInicial = ArgumentCaptor.forClass(BigDecimal.class);
        verify(servico).atualizar(eq(USUARIO), eq(id), eq("Corrente"), saldoInicial.capture());
        assertThat(saldoInicial.getValue()).isEqualByComparingTo("200.00");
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
    void deveRetornar409SemVazarDetalhesQuandoAContaEstaEmUso() throws Exception {
        UUID id = UUID.randomUUID();
        doThrow(new DataIntegrityViolationException("viola fk_lancamento_conta"))
                .when(servico).remover(USUARIO, id);

        mockMvc.perform(delete(URL + "/" + id))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Conflito de integridade"))
                .andExpect(result -> assertThat(result.getResponse().getContentAsString())
                        .doesNotContain("fk_lancamento_conta"));
    }
}