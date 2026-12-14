package com.example.fintrack;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.UUID;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import com.example.fintrack.config.PaginacaoConfig;
import com.example.fintrack.config.SegurancaConfig;

/**
 * Para os testes {@code @WebMvcTest}:
 * <ul>
 *   <li>importa a {@link SegurancaConfig} e a {@link PaginacaoConfig} reais (as mesmas regras de
 *       produção; o {@code @WebMvcTest} não carrega classes {@code @Configuration} sozinho);</li>
 *   <li>toda requisição do MockMvc sai com um JWT cujo "sub" é {@link #ID}.</li>
 * </ul>
 * O {@code jwt()} do spring-security-test monta a autenticação direto, sem assinar nem
 * conferir token: aqui testamos o controller, e o token em si é testado no TokenServicoTest.
 * Use com {@code @Import(UsuarioLogadoNosTestesWeb.class)}.
 */
@TestConfiguration(proxyBeanMethods = false)
@Import({ SegurancaConfig.class, PaginacaoConfig.class })
public class UsuarioLogadoNosTestesWeb {

    public static final UUID ID = UUID.fromString("00000000-0000-0000-0000-0000000000d1");

    @Bean
    MockMvcBuilderCustomizer usuarioLogadoEmTodaRequisicao() {
        return mockMvc -> mockMvc.defaultRequest(
                get("/").with(jwt().jwt(token -> token.subject(ID.toString()))));
    }
}
