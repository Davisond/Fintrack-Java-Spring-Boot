package com.example.fintrack.auth;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.example.fintrack.config.FintrackPropriedades;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Proteção contra força bruta no login: conta as falhas (respostas 401) por IP. Depois de
 * {@code maxFalhas} falhas dentro da janela, o login desse IP responde 429 Too Many Requests,
 * até a janela acabar, mesmo com a senha certa. Um login bem-sucedido zera a contagem.
 *
 * Só falhas contam: quem acerta a senha nunca é bloqueado por logar várias vezes.
 *
 * As contagens ficam em memória (Caffeine, no máximo 10 mil IPs). Com mais de uma instância
 * da API, cada uma contaria separado; aí o lugar delas seria um armazenamento compartilhado
 * (Redis, por exemplo).
 */
@Component
public class LimiteDeLoginFiltro extends OncePerRequestFilter {

    static final String ROTA_LOGIN = "/api/v1/auth/login";

    private static final Logger log = LoggerFactory.getLogger(LimiteDeLoginFiltro.class);

    /** Falhas de um IP desde o início da janela atual. Imutável: cada falha cria um novo. */
    record Falhas(Instant inicio, int quantidade) {
    }

    private final int maxFalhas;
    private final Duration janela;
    private final Clock relogio;
    private final Cache<String, Falhas> falhasPorIp;

    public LimiteDeLoginFiltro(FintrackPropriedades propriedades, Clock relogio) {
        this.maxFalhas = propriedades.login().maxFalhas();
        this.janela = propriedades.login().janela();
        this.relogio = relogio;
        this.falhasPorIp = Caffeine.newBuilder()
                .maximumSize(10_000)
                // só para liberar memória: quem decide se a janela acabou é o relógio, em janelaAtiva()
                .expireAfterWrite(janela)
                .build();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest requisicao) {
        return !(HttpMethod.POST.matches(requisicao.getMethod()) && ROTA_LOGIN.equals(requisicao.getRequestURI()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest requisicao, HttpServletResponse resposta,
                                    FilterChain cadeia) throws ServletException, IOException {
        // getRemoteAddr é o IP de quem abriu a conexão. O cabeçalho X-Forwarded-For não é usado:
        // qualquer cliente pode inventá-lo e trocar de "IP" a cada tentativa
        String ip = requisicao.getRemoteAddr();
        Falhas falhas = janelaAtiva(ip);

        if (falhas != null && falhas.quantidade() >= maxFalhas) {
            // sem o IP no log: endereço IP é dado pessoal
            log.warn("Login bloqueado: limite de {} falhas atingido", maxFalhas);
            recusar(resposta, falhas);
            return;
        }

        cadeia.doFilter(requisicao, resposta);

        int status = resposta.getStatus();
        if (status == HttpStatus.UNAUTHORIZED.value()) {
            registrarFalha(ip);
        } else if (status >= 200 && status < 300) {
            falhasPorIp.invalidate(ip);
        }
    }

    /** As falhas do IP, se a janela delas ainda não acabou. */
    private Falhas janelaAtiva(String ip) {
        Falhas falhas = falhasPorIp.getIfPresent(ip);
        if (falhas == null || !relogio.instant().isBefore(fimDaJanela(falhas))) {
            return null;
        }
        return falhas;
    }

    private void registrarFalha(String ip) {
        Instant agora = relogio.instant();
        // compute é atômico por chave: duas falhas simultâneas do mesmo IP não se perdem
        falhasPorIp.asMap().compute(ip, (chave, atual) ->
                atual == null || !agora.isBefore(fimDaJanela(atual))
                        ? new Falhas(agora, 1)
                        : new Falhas(atual.inicio(), atual.quantidade() + 1));
    }

    private Instant fimDaJanela(Falhas falhas) {
        return falhas.inicio().plus(janela);
    }

    /** 429 no mesmo formato Problem Details dos outros erros, com o cabeçalho Retry-After. */
    private void recusar(HttpServletResponse resposta, Falhas falhas) throws IOException {
        long segundos = Math.max(1, Duration.between(relogio.instant(), fimDaJanela(falhas)).toSeconds());
        resposta.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        resposta.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(segundos));
        resposta.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        resposta.setCharacterEncoding("UTF-8");
        resposta.getWriter().write("""
                {"type":"about:blank","title":"Muitas tentativas de login","status":429,\
                "detail":"Muitas tentativas de login com falha. Tente de novo em %d segundos.",\
                "instance":"%s"}""".formatted(segundos, ROTA_LOGIN));
    }
}
