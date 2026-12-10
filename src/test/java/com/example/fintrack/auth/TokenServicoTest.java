package com.example.fintrack.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import com.example.fintrack.config.JwtPropriedades;
import com.example.fintrack.config.SegurancaConfig;
import com.example.fintrack.usuario.Usuario;

class TokenServicoTest {

    private static final String SEGREDO = "segredo-falso-so-para-testes-com-mais-de-32-bytes";
    private static final String OUTRO_SEGREDO = "outro-segredo-falso-que-o-servidor-nao-conhece-xx";
    private static final UUID ID_USUARIO = UUID.fromString("00000000-0000-0000-0000-0000000000a1");

    private final SegurancaConfig config = new SegurancaConfig();
    private final JwtPropriedades propriedades = new JwtPropriedades(SEGREDO, Duration.ofHours(1));
    private final SecretKey chave = config.chaveJwt(propriedades);
    private final JwtDecoder decoder = config.jwtDecoder(chave);

    @Test
    void deveGerarTokenAceitoPeloDecoderComOIdDoUsuarioNoSubject() {
        Instant agora = Instant.now();
        String token = servicoComRelogio(agora, chave).gerar(usuario());

        Jwt jwt = decoder.decode(token);

        assertThat(jwt.getSubject()).isEqualTo(ID_USUARIO.toString());
        assertThat(jwt.getClaimAsString("email")).isEqualTo("ana@exemplo.com");
        assertThat(jwt.getHeaders()).containsEntry("alg", "HS256");
        assertThat(jwt.getExpiresAt()).isEqualTo(agora.plus(Duration.ofHours(1)).truncatedTo(ChronoUnit.SECONDS));
    }

    @Test
    void deveRecusarTokenExpirado() {
        // emitido há 2 horas com validade de 1 hora: venceu há 1 hora
        String token = servicoComRelogio(Instant.now().minus(Duration.ofHours(2)), chave).gerar(usuario());

        assertThatThrownBy(() -> decoder.decode(token))
                .isInstanceOf(JwtException.class)
                .hasMessageContaining("expired");
    }

    @Test
    void deveRecusarTokenAssinadoComOutroSegredo() {
        SecretKey chaveDoAtacante = config.chaveJwt(new JwtPropriedades(OUTRO_SEGREDO, Duration.ofHours(1)));
        String tokenForjado = servicoComRelogio(Instant.now(), chaveDoAtacante).gerar(usuario());

        assertThatThrownBy(() -> decoder.decode(tokenForjado)).isInstanceOf(JwtException.class);
    }

    @Test
    void deveRecusarTokenComConteudoAlterado() {
        String token = servicoComRelogio(Instant.now(), chave).gerar(usuario());
        String[] partes = token.split("\\.");
        // troca o conteúdo (parte do meio) mantendo a assinatura original
        String outroConteudo = servicoComRelogio(Instant.now(), chave).gerar(outroUsuario()).split("\\.")[1];
        String adulterado = partes[0] + "." + outroConteudo + "." + partes[2];

        assertThatThrownBy(() -> decoder.decode(adulterado)).isInstanceOf(JwtException.class);
    }

    @Test
    void naoDeveAceitarSegredoComMenosDe32Bytes() {
        assertThatThrownBy(() -> new JwtPropriedades("curto", Duration.ofHours(1)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }

    // ---------- apoio ----------

    private TokenServico servicoComRelogio(Instant instante, SecretKey chaveDeAssinatura) {
        Clock relogio = Clock.fixed(instante, ZoneOffset.UTC);
        return new TokenServico(config.jwtEncoder(chaveDeAssinatura), propriedades, relogio);
    }

    private static Usuario usuario() {
        Usuario usuario = mock(Usuario.class);
        when(usuario.getId()).thenReturn(ID_USUARIO);
        when(usuario.getEmail()).thenReturn("ana@exemplo.com");
        return usuario;
    }

    private static Usuario outroUsuario() {
        Usuario usuario = mock(Usuario.class);
        when(usuario.getId()).thenReturn(UUID.fromString("00000000-0000-0000-0000-0000000000b2"));
        when(usuario.getEmail()).thenReturn("bruno@exemplo.com");
        return usuario;
    }
}
