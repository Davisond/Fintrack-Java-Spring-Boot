package com.example.fintrack.observabilidade;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Dá um identificador a cada requisição e o coloca no MDC, um mapa por thread que o
 * Logback lê ao escrever cada linha. O padrão de log (logging.pattern.correlation no
 * application.yml) imprime esse id, então todas as linhas de uma mesma requisição,
 * de qualquer classe, saem com o mesmo requestId.
 *
 * Roda antes de todos os outros filtros (inclusive os do Spring Security), para que
 * até as linhas de log de um 401 tenham o id.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFiltro extends OncePerRequestFilter {

    public static final String CABECALHO = "X-Request-Id";
    public static final String CHAVE_MDC = "requestId";

    private static final Logger log = LoggerFactory.getLogger(RequestIdFiltro.class);

    /**
     * Só aceita o id vindo do cliente se for curto e só com letras, números e hífen.
     * Sem isso, alguém poderia mandar quebras de linha e forjar linhas falsas no log.
     */
    private static final Pattern ID_SEGURO = Pattern.compile("[A-Za-z0-9-]{1,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest requisicao, HttpServletResponse resposta,
                                    FilterChain cadeia) throws ServletException, IOException {
        String requestId = idDaRequisicao(requisicao);
        long inicio = System.nanoTime();
        MDC.put(CHAVE_MDC, requestId);
        // devolvido ao cliente: quem reportar um erro pode informar o id para achar os logs
        resposta.setHeader(CABECALHO, requestId);
        try {
            cadeia.doFilter(requisicao, resposta);
        } finally {
            long duracaoMs = (System.nanoTime() - inicio) / 1_000_000;
            // só método e caminho: a query string e os cabeçalhos podem ter dados pessoais ou o token
            log.info("{} {} -> {} ({} ms)", requisicao.getMethod(), requisicao.getRequestURI(),
                    resposta.getStatus(), duracaoMs);
            // a thread volta para o pool do Tomcat e atende outra requisição: o id não pode ficar nela
            MDC.remove(CHAVE_MDC);
        }
    }

    private static String idDaRequisicao(HttpServletRequest requisicao) {
        String recebido = requisicao.getHeader(CABECALHO);
        if (recebido != null && ID_SEGURO.matcher(recebido).matches()) {
            return recebido;
        }
        return UUID.randomUUID().toString();
    }
}
