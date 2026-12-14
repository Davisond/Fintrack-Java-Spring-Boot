package com.example.fintrack.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.example.fintrack.PropriedadesDeTeste;

import jakarta.servlet.FilterChain;

/**
 * Teste unitário do filtro, sem Spring: o "controller" é uma FilterChain que responde o
 * status que o teste mandar, e o relógio é avançado à mão para atravessar a janela.
 * Nas PropriedadesDeTeste o limite é de 3 falhas em 15 minutos.
 */
class LimiteDeLoginFiltroTest {

    private static final String IP_ATACANTE = "203.0.113.10";
    private static final String OUTRO_IP = "198.51.100.7";

    /** Relógio que o teste pode avançar. */
    private static final class RelogioAjustavel extends Clock {
        private Instant agora = Instant.parse("2026-12-13T12:00:00Z");

        void avancar(Duration tempo) {
            agora = agora.plus(tempo);
        }

        @Override
        public Instant instant() {
            return agora;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zona) {
            return this;
        }
    }

    private final RelogioAjustavel relogio = new RelogioAjustavel();
    private final LimiteDeLoginFiltro filtro = new LimiteDeLoginFiltro(PropriedadesDeTeste.padrao(), relogio);

    /** Quantas requisições chegaram ao "controller" (não foram barradas pelo filtro). */
    private final AtomicInteger chegaramAoController = new AtomicInteger();

    @Test
    void deveDeixarPassarAsPrimeirasFalhasEBloquearDepoisDoLimite() throws Exception {
        for (int i = 0; i < 3; i++) {
            assertThat(login(IP_ATACANTE, 401).getStatus()).isEqualTo(401);
        }

        MockHttpServletResponse quarta = login(IP_ATACANTE, 200);

        assertThat(quarta.getStatus()).isEqualTo(429);
        assertThat(quarta.getContentType()).startsWith("application/problem+json");
        assertThat(quarta.getContentAsString()).contains("\"status\":429", "Muitas tentativas");
        assertThat(quarta.getHeader("Retry-After")).isEqualTo(String.valueOf(15 * 60));
        // a quarta nem chega ao controller, mesmo que a senha estivesse certa
        assertThat(chegaramAoController).hasValue(3);
    }

    @Test
    void deveLiberarQuandoAJanelaAcaba() throws Exception {
        for (int i = 0; i < 3; i++) {
            login(IP_ATACANTE, 401);
        }
        relogio.avancar(Duration.ofMinutes(10));
        assertThat(login(IP_ATACANTE, 200).getStatus()).isEqualTo(429);
        assertThat(login(IP_ATACANTE, 200).getHeader("Retry-After")).isEqualTo(String.valueOf(5 * 60));

        relogio.avancar(Duration.ofMinutes(5));

        assertThat(login(IP_ATACANTE, 200).getStatus()).isEqualTo(200);
    }

    @Test
    void loginComSucessoDeveZerarAsFalhas() throws Exception {
        login(IP_ATACANTE, 401);
        login(IP_ATACANTE, 401);
        login(IP_ATACANTE, 200);

        // contagem zerada: mais 3 falhas ainda passam
        for (int i = 0; i < 3; i++) {
            assertThat(login(IP_ATACANTE, 401).getStatus()).isEqualTo(401);
        }
        assertThat(login(IP_ATACANTE, 200).getStatus()).isEqualTo(429);
    }

    @Test
    void bloqueioDeUmIpNaoAfetaOutro() throws Exception {
        for (int i = 0; i < 3; i++) {
            login(IP_ATACANTE, 401);
        }

        assertThat(login(IP_ATACANTE, 200).getStatus()).isEqualTo(429);
        assertThat(login(OUTRO_IP, 200).getStatus()).isEqualTo(200);
    }

    @Test
    void loginsComSucessoNuncaSaoBloqueados() throws Exception {
        for (int i = 0; i < 10; i++) {
            assertThat(login(IP_ATACANTE, 200).getStatus()).isEqualTo(200);
        }
    }

    @Test
    void naoDeveFiltrarOutrasRotas() throws Exception {
        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest registro = new MockHttpServletRequest("POST", "/api/v1/auth/registro");
            registro.setRemoteAddr(IP_ATACANTE);
            MockHttpServletResponse resposta = new MockHttpServletResponse();
            filtro.doFilter(registro, resposta, responde(401));
            assertThat(resposta.getStatus()).isEqualTo(401);
        }

        assertThat(login(IP_ATACANTE, 200).getStatus()).isEqualTo(200);
    }

    // ---------- apoio ----------

    private MockHttpServletResponse login(String ip, int statusDoController) throws Exception {
        MockHttpServletRequest requisicao = new MockHttpServletRequest("POST", LimiteDeLoginFiltro.ROTA_LOGIN);
        requisicao.setRemoteAddr(ip);
        MockHttpServletResponse resposta = new MockHttpServletResponse();
        filtro.doFilter(requisicao, resposta, responde(statusDoController));
        return resposta;
    }

    private FilterChain responde(int status) {
        return (req, resp) -> {
            chegaramAoController.incrementAndGet();
            ((MockHttpServletResponse) resp).setStatus(status);
        };
    }
}
