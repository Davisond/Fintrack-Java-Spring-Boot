package com.example.fintrack.config;

import static org.hamcrest.Matchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.example.fintrack.auth.TokenServico;
import com.example.fintrack.conta.ContaController;
import com.example.fintrack.conta.ContaServico;
import com.example.fintrack.usuario.Usuario;

/**
 * Autenticação de ponta a ponta na camada web: a SegurancaConfig real confere tokens
 * gerados pelo TokenServico real. Usa o endpoint de contas só como exemplo de rota protegida.
 */
@WebMvcTest(ContaController.class)
@Import(SegurancaConfig.class)
class SegurancaWebTest {

    private static final String URL = "/api/v1/contas";
    private static final UUID ID_USUARIO = UUID.fromString("00000000-0000-0000-0000-0000000000a1");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtEncoder encoderDaApi;

    @Autowired
    private JwtPropriedades propriedades;

    @MockitoBean
    private ContaServico servico;

    @Test
    void semTokenDeveRetornar401ComCabecalhoBearer() throws Exception {
        mockMvc.perform(get(URL))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", startsWith("Bearer")));

        verifyNoInteractions(servico);
    }

    @Test
    void comTokenValidoDeveRetornar200EUsarOIdDoToken() throws Exception {
        when(servico.listarComSaldo(ID_USUARIO)).thenReturn(List.of());

        mockMvc.perform(get(URL).header("Authorization", "Bearer " + token(Instant.now(), encoderDaApi)))
                .andExpect(status().isOk());

        verify(servico).listarComSaldo(ID_USUARIO);
    }

    @Test
    void comTokenExpiradoDeveRetornar401() throws Exception {
        // emitido há 2 horas, validade de 1 hora
        String vencido = token(Instant.now().minus(Duration.ofHours(2)), encoderDaApi);

        mockMvc.perform(get(URL).header("Authorization", "Bearer " + vencido))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(servico);
    }

    @Test
    void comTokenAssinadoComOutroSegredoDeveRetornar401() throws Exception {
        SegurancaConfig config = new SegurancaConfig();
        JwtEncoder encoderDoAtacante = config.jwtEncoder(config.chaveJwt(
                new JwtPropriedades("segredo-que-a-api-nao-conhece-com-32-bytes-ou-mais", Duration.ofHours(1))));

        mockMvc.perform(get(URL).header("Authorization", "Bearer " + token(Instant.now(), encoderDoAtacante)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(servico);
    }

    @Test
    void comTokenAdulteradoDeveRetornar401() throws Exception {
        String[] partes = token(Instant.now(), encoderDaApi).split("\\.");
        // troca uma letra do meio da assinatura (a última carrega bits de enchimento do base64)
        char[] assinatura = partes[2].toCharArray();
        int meio = assinatura.length / 2;
        assinatura[meio] = assinatura[meio] == 'A' ? 'B' : 'A';
        String adulterado = partes[0] + "." + partes[1] + "." + new String(assinatura);

        mockMvc.perform(get(URL).header("Authorization", "Bearer " + adulterado))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(servico);
    }

    @Test
    void comTokenMalformadoDeveRetornar401() throws Exception {
        mockMvc.perform(get(URL).header("Authorization", "Bearer isto-nao-e-um-jwt"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(servico);
    }

    /** Gera um token pelo mesmo caminho do login: TokenServico com o relógio parado no instante dado. */
    private String token(Instant emitidoEm, JwtEncoder encoder) {
        Usuario usuario = mock(Usuario.class);
        when(usuario.getId()).thenReturn(ID_USUARIO);
        when(usuario.getEmail()).thenReturn("ana@exemplo.com");
        return new TokenServico(encoder, propriedades, Clock.fixed(emitidoEm, ZoneOffset.UTC)).gerar(usuario);
    }
}
