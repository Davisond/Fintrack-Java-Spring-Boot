package com.example.fintrack.observabilidade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;

/** Teste unitário: o filtro é chamado direto, com requisição e resposta falsas do spring-test. */
class RequestIdFiltroTest {

    private final RequestIdFiltro filtro = new RequestIdFiltro();
    private final MockHttpServletRequest requisicao = new MockHttpServletRequest("GET", "/api/v1/contas");
    private final MockHttpServletResponse resposta = new MockHttpServletResponse();

    /** Guarda o que estava no MDC enquanto a requisição era processada. */
    private final AtomicReference<String> idDuranteARequisicao = new AtomicReference<>();
    private final FilterChain cadeia = (req, resp) -> idDuranteARequisicao.set(MDC.get(RequestIdFiltro.CHAVE_MDC));

    @AfterEach
    void limparMdc() {
        MDC.clear();
    }

    @Test
    void deveGerarUmIdColocarNoMdcDuranteARequisicaoEDevolverNoCabecalho() throws Exception {
        filtro.doFilter(requisicao, resposta, cadeia);

        assertThat(idDuranteARequisicao.get()).isNotBlank();
        assertThat(resposta.getHeader(RequestIdFiltro.CABECALHO)).isEqualTo(idDuranteARequisicao.get());
    }

    @Test
    void deveGerarIdsDiferentesParaRequisicoesDiferentes() throws Exception {
        filtro.doFilter(requisicao, resposta, cadeia);
        String primeiro = idDuranteARequisicao.get();

        filtro.doFilter(new MockHttpServletRequest("GET", "/api/v1/contas"), new MockHttpServletResponse(), cadeia);

        assertThat(idDuranteARequisicao.get()).isNotEqualTo(primeiro);
    }

    @Test
    void deveReaproveitarOIdEnviadoPeloClienteQuandoForSeguro() throws Exception {
        requisicao.addHeader(RequestIdFiltro.CABECALHO, "pedido-123-abc");

        filtro.doFilter(requisicao, resposta, cadeia);

        assertThat(idDuranteARequisicao.get()).isEqualTo("pedido-123-abc");
    }

    @ParameterizedTest
    @ValueSource(strings = { "linha1\nINFO linha forjada", "com espaço", "" })
    void deveIgnorarIdDoClienteComCaracteresPerigososOuVazio(String recebido) throws Exception {
        requisicao.addHeader(RequestIdFiltro.CABECALHO, recebido);

        filtro.doFilter(requisicao, resposta, cadeia);

        assertThat(idDuranteARequisicao.get()).isNotEqualTo(recebido).matches("[0-9a-f-]{36}");
    }

    @Test
    void deveRecusarIdDoClienteLongoDemais() throws Exception {
        String longo = "a".repeat(65);
        requisicao.addHeader(RequestIdFiltro.CABECALHO, longo);

        filtro.doFilter(requisicao, resposta, cadeia);

        assertThat(idDuranteARequisicao.get()).isNotEqualTo(longo);
    }

    @Test
    void deveLimparOMdcNoFimMesmoQuandoARequisicaoFalha() {
        FilterChain cadeiaQueFalha = (req, resp) -> {
            throw new ServletException("falha no meio da requisição");
        };

        assertThatThrownBy(() -> filtro.doFilter(requisicao, resposta, cadeiaQueFalha))
                .isInstanceOf(ServletException.class);

        // a thread volta para o pool: se o id ficasse, apareceria nos logs da próxima requisição
        assertThat(MDC.get(RequestIdFiltro.CHAVE_MDC)).isNull();
    }
}
